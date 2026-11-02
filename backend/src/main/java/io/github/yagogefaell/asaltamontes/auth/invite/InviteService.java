package io.github.yagogefaell.asaltamontes.auth.invite;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import io.github.yagogefaell.asaltamontes.admin.domain.AdminAction;
import io.github.yagogefaell.asaltamontes.admin.domain.AdminAuditLog;
import io.github.yagogefaell.asaltamontes.admin.repository.AdminAuditLogRepository;
import io.github.yagogefaell.asaltamontes.auth.invite.InviteCodeRepository.Redeemer;
import io.github.yagogefaell.asaltamontes.auth.invite.InviteCodeRepository.Row;
import io.github.yagogefaell.asaltamontes.common.exceptions.ConflictException;
import io.github.yagogefaell.asaltamontes.common.exceptions.ForbiddenException;
import io.github.yagogefaell.asaltamontes.common.exceptions.InvalidInviteException;
import io.github.yagogefaell.asaltamontes.common.exceptions.InviteRequiredException;
import io.github.yagogefaell.asaltamontes.common.exceptions.NotFoundException;
import io.github.yagogefaell.asaltamontes.common.pagination.OpaqueCursor;
import io.github.yagogefaell.asaltamontes.community.dto.CursorPageDto;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccountRole;
import lombok.RequiredArgsConstructor;

/**
 * Invitation codes (T25a). The plain code exists only in the response that creates it; the database keeps its SHA-256.
 * With 10 characters of a 31-symbol alphabet (about 49 bits) a SHA-256 without salt is enough: the hash only has to
 * keep a leaked database from being a list of valid codes, and guessing is stopped by entropy plus the rate limit.
 *
 * <p>The redemption is one conditional UPDATE inside the transaction that creates the account, so a failed
 * registration consumes nothing and two simultaneous registrations cannot both take the last use.
 */
@Service
@RequiredArgsConstructor
public class InviteService {

    /** No 0/O/1/I/L: a code read aloud or typed from a message is hard to get wrong. */
    static final String ALPHABET = "23456789ABCDEFGHJKMNPQRSTUVWXYZ";
    static final int CODE_LENGTH = 10;
    private static final int DEFAULT_LIMIT = 20;
    private static final int MAX_LIMIT = 50;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final InviteCodeRepository codes;
    private final InviteRedemptionRepository redemptions;
    private final AdminAuditLogRepository auditLog;
    private final RegistrationProperties registration;

    public RegistrationMode mode() {
        return registration.getMode();
    }

    // ---- Redemption (registration and Google) ----

    public boolean isInviteOnly() {
        return registration.getMode() == RegistrationMode.INVITE_ONLY;
    }

    /**
     * Takes one use of {@code rawCode}. Must run inside the transaction that creates the account. Missing, unknown,
     * expired, revoked and used-up codes all throw the same {@link InvalidInviteException}.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public Long redeem(String rawCode) {
        if (rawCode == null || rawCode.isBlank()) {
            throw new InvalidInviteException();
        }
        String hash = hash(rawCode);
        if (codes.redeem(hash, Instant.now()) == 0) {
            throw new InvalidInviteException();
        }
        return codes.findIdByHash(hash).orElseThrow(InvalidInviteException::new);
    }

    /** Registration with the mode applied: in OPEN nothing is checked or consumed (a code sent anyway is ignored). */
    @Transactional(propagation = Propagation.MANDATORY)
    public Long redeemIfRequired(String rawCode) {
        return isInviteOnly() ? redeem(rawCode) : null;
    }

    /** Google: a brand new account without code is a different error, so the front can restart the flow. */
    @Transactional(propagation = Propagation.MANDATORY)
    public Long redeemForGoogle(String rawCode) {
        if (!isInviteOnly()) {
            return null;
        }
        if (rawCode == null || rawCode.isBlank()) {
            throw new InviteRequiredException();
        }
        return redeem(rawCode);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void recordRedemption(Long inviteId, Long userId) {
        if (inviteId != null) {
            redemptions.save(new InviteRedemption(userId, inviteId));
        }
    }

    // ---- Admin ----

    public record Created(UUID id, String code, int maxUses, Instant expiresAt, String note, Instant createdAt) {
    }

    public record Redeemed(String username, Instant redeemedAt) {
    }

    public record Listed(UUID id, String status, int maxUses, int usedCount, Instant expiresAt, Instant revokedAt,
                         String note, Instant createdAt, String createdBy, List<Redeemed> redeemedBy) {
    }

    @Transactional
    public Created create(UserAccount actor, Integer maxUses, Integer expiresInDays, String note) {
        requireAdmin(actor);
        InviteCode invite = new InviteCode();
        invite.setCreatedBy(actor.getId());
        invite.setMaxUses(maxUses == null ? 1 : maxUses);
        invite.setExpiresAt(expiresInDays == null ? null : Instant.now().plus(expiresInDays, ChronoUnit.DAYS));
        invite.setNote(note == null || note.isBlank() ? null : note.strip());
        // 49 bits of entropy: a collision is a theoretical case, and the unique index would turn it into a 500
        String code = generate();
        invite.setCodeHash(hash(code));
        codes.saveAndFlush(invite);
        audit(actor.getId(), AdminAction.INVITE_CREATED, invite.getPublicId(), invite.getNote());
        return new Created(invite.getPublicId(), code, invite.getMaxUses(), invite.getExpiresAt(), invite.getNote(),
                invite.getCreatedAt());
    }

    @Transactional(readOnly = true)
    public CursorPageDto<Listed> list(UserAccount actor, String before, Integer limit) {
        requireAdmin(actor);
        int size = limit == null ? DEFAULT_LIMIT : Math.min(Math.max(limit, 1), MAX_LIMIT);
        OpaqueCursor cursor = OpaqueCursor.decode(before, OpaqueCursor.INVITE);
        List<Row> rows = cursor == null
                ? codes.firstPage(Limit.of(size + 1))
                : codes.pageBefore(cursor.order().toInstant(ZoneOffset.UTC), cursor.publicId(), Limit.of(size + 1));
        boolean more = rows.size() > size;
        List<Row> page = more ? rows.subList(0, size) : rows;
        String next = null;
        if (more) {
            Row last = page.get(page.size() - 1);
            next = OpaqueCursor.encode(OpaqueCursor.INVITE, LocalDateTime.ofInstant(last.createdAt(), ZoneOffset.UTC), last.id());
        }
        Map<Long, List<Redeemed>> byInvite = new HashMap<>();
        if (!page.isEmpty()) {
            for (Redeemer r : codes.redeemers(page.stream().map(Row::internalId).toList())) {
                byInvite.computeIfAbsent(r.inviteId(), k -> new java.util.ArrayList<>()).add(new Redeemed(r.username(), r.redeemedAt()));
            }
        }
        Instant now = Instant.now();
        List<Listed> items = page.stream().map(r -> new Listed(r.id(), status(r, now), r.maxUses(), r.usedCount(),
                r.expiresAt(), r.revokedAt(), r.note(), r.createdAt(), r.createdBy(),
                byInvite.getOrDefault(r.internalId(), List.of()))).toList();
        return new CursorPageDto<>(items, next);
    }

    @Transactional
    public void revoke(UserAccount actor, UUID publicId) {
        requireAdmin(actor);
        Long id = codes.findIdByPublicId(publicId).orElseThrow(() -> new NotFoundException("Invitación no encontrada"));
        if (codes.revoke(id, Instant.now()) == 0) {
            throw new ConflictException("La invitación ya está revocada");
        }
        audit(actor.getId(), AdminAction.INVITE_REVOKED, publicId, null);
    }

    // ---- Internals ----

    private static String status(Row r, Instant now) {
        if (r.revokedAt() != null) {
            return "REVOKED";
        }
        if (r.usedCount() >= r.maxUses()) {
            return "EXHAUSTED";
        }
        if (r.expiresAt() != null && !r.expiresAt().isAfter(now)) {
            return "EXPIRED";
        }
        return "ACTIVE";
    }

    private void audit(Long actorId, AdminAction action, UUID inviteId, String note) {
        AdminAuditLog entry = new AdminAuditLog();
        entry.setActorId(actorId);
        entry.setAction(action);
        entry.setTargetPublicId(inviteId);
        entry.setNote(note);
        auditLog.save(entry);
    }

    private static void requireAdmin(UserAccount actor) {
        if (actor == null || actor.getRole() != UserAccountRole.ADMIN) {
            throw new ForbiddenException("No tienes permiso para esto");
        }
    }

    static String generate() {
        StringBuilder sb = new StringBuilder(CODE_LENGTH);
        for (int i = 0; i < CODE_LENGTH; i++) {
            sb.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        }
        return sb.toString();
    }

    /** Case, spaces and dashes do not matter ("abcd-efgh ij" is "ABCDEFGHIJ"). */
    static String normalize(String raw) {
        return raw.toUpperCase(Locale.ROOT).replaceAll("[\\s-]", "");
    }

    static String hash(String raw) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(normalize(raw).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is always available", e);
        }
    }
}
