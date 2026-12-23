package io.github.yagogefaell.asaltamontes.community.service;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import io.github.yagogefaell.asaltamontes.admin.domain.AdminAction;
import io.github.yagogefaell.asaltamontes.admin.domain.AdminAuditLog;
import io.github.yagogefaell.asaltamontes.admin.repository.AdminAuditLogRepository;
import io.github.yagogefaell.asaltamontes.auth.service.VerificationProperties;
import io.github.yagogefaell.asaltamontes.auth.service.VerifiedGuard;
import io.github.yagogefaell.asaltamontes.common.exceptions.ConflictException;
import io.github.yagogefaell.asaltamontes.common.exceptions.ForbiddenException;
import io.github.yagogefaell.asaltamontes.common.exceptions.NotFoundException;
import io.github.yagogefaell.asaltamontes.common.i18n.MessageKey;
import io.github.yagogefaell.asaltamontes.common.pagination.OpaqueCursor;
import io.github.yagogefaell.asaltamontes.community.domain.Community;
import io.github.yagogefaell.asaltamontes.community.domain.CommunityMember;
import io.github.yagogefaell.asaltamontes.community.domain.CommunityRole;
import io.github.yagogefaell.asaltamontes.community.domain.CommunityVerificationRequest;
import io.github.yagogefaell.asaltamontes.community.domain.MemberStatus;
import io.github.yagogefaell.asaltamontes.community.domain.VerificationStatus;
import io.github.yagogefaell.asaltamontes.community.dto.AdminVerificationRequestDto;
import io.github.yagogefaell.asaltamontes.community.dto.CursorPageDto;
import io.github.yagogefaell.asaltamontes.community.dto.VerificationRequestDto;
import io.github.yagogefaell.asaltamontes.community.dto.VerificationRequestInputDto;
import io.github.yagogefaell.asaltamontes.community.repository.CommunityMemberRepository;
import io.github.yagogefaell.asaltamontes.community.repository.CommunityRepository;
import io.github.yagogefaell.asaltamontes.community.repository.CommunityVerificationRequestRepository;
import io.github.yagogefaell.asaltamontes.community.repository.CommunityVerificationRequestRepository.QueueRow;
import io.github.yagogefaell.asaltamontes.infrastructure.ratelimit.UserActionLimiter;
import io.github.yagogefaell.asaltamontes.report.domain.ReportTargetType;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccountRole;
import lombok.RequiredArgsConstructor;

/**
 * The "Verificada" seal of a community (T33). The owner asks, an admin approves or rejects from the panel. The seal is
 * lost when the name or the owner changes: every path that does either calls {@link #revokeIfVerified} in its own
 * transaction, and that is the only place that takes the seal away automatically.
 *
 * <p>Reason, link and requester are only read by the owner and the admins; public DTOs carry just {@code verified}.
 */
@Service
@RequiredArgsConstructor
public class CommunityVerificationService {

    private static final MessageKey NOT_FOUND = MessageKey.of("community.notFound");
    private static final int DEFAULT_LIMIT = 20;
    private static final int MAX_LIMIT = 50;

    private final CommunityRepository communityRepository;
    private final CommunityMemberRepository memberRepository;
    private final CommunityVerificationRequestRepository requestRepository;
    private final AdminAuditLogRepository auditLog;
    private final UserActionLimiter limiter;
    private final VerifiedGuard verifiedGuard;
    private final VerificationProperties properties;

    // ---- Owner ----

    @Transactional
    public VerificationRequestDto request(String slug, VerificationRequestInputDto input, UserAccount user) {
        limiter.verificationRequest(user.getId());
        verifiedGuard.require(user);
        Long communityId = requireOwner(slug, user);
        Community community = communityRepository.lockById(communityId)
                // Merged or deleted while waiting for the lock (BUG-161): the request would stay in an empty community
                .filter(c -> c.getMergedIntoId() == null && c.getDeletedAt() == null)
                .orElseThrow(() -> new NotFoundException(NOT_FOUND));
        if (community.getVerifiedAt() != null) {
            throw new ConflictException(MessageKey.of("community.verification.already"));
        }
        if (requestRepository.existsPending(communityId)) {
            throw new ConflictException(MessageKey.of("community.verification.pending"));
        }
        Instant again = cooldownEnd(communityId);
        if (again != null && again.isAfter(Instant.now())) {
            throw new ConflictException(MessageKey.of("community.verification.cooldown", again.atZone(ZoneOffset.UTC).toLocalDate().toString()));
        }
        CommunityVerificationRequest request = new CommunityVerificationRequest();
        request.setCommunityId(communityId);
        request.setRequestedById(user.getId());
        request.setReason(input.reason().strip());
        request.setLink(input.link() == null || input.link().isBlank() ? null : input.link().strip());
        try {
            // The partial unique index is the real guard; the lock above makes this branch an edge case
            requestRepository.saveAndFlush(request);
        } catch (DataIntegrityViolationException e) {
            throw new ConflictException(MessageKey.of("community.verification.pending"));
        }
        return toDto(request);
    }

    /** Her last request for this community, or null (the controller answers 204). */
    @Transactional(readOnly = true)
    public VerificationRequestDto mine(String slug, UserAccount user) {
        Long communityId = requireOwner(slug, user);
        List<CommunityVerificationRequest> latest = requestRepository.findLatest(communityId, Limit.of(1));
        return latest.isEmpty() ? null : toDto(latest.get(0));
    }

    // ---- Loss of the seal ----

    /**
     * Called, inside the transaction of the change, when the name or the owner of {@code community} changes. A pending
     * request is closed as CANCELLED (it was for another name or owner); if the community was verified, the seal goes
     * and the audit log records it. A community without seal and without request leaves no trace.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void revokeIfVerified(Community community, Long actorId) {
        requestRepository.cancelPending(community.getId(), Instant.now());
        if (community.getVerifiedAt() == null) {
            return;
        }
        community.setVerifiedAt(null);
        communityRepository.save(community);
        audit(actorId, AdminAction.COMMUNITY_UNVERIFIED_AUTO, community, null);
    }

    // ---- Admin ----

    @Transactional(readOnly = true)
    public CursorPageDto<AdminVerificationRequestDto> queue(UserAccount actor, String before, Integer limit) {
        requireAdmin(actor);
        int size = limit == null ? DEFAULT_LIMIT : Math.min(Math.max(limit, 1), MAX_LIMIT);
        OpaqueCursor cursor = OpaqueCursor.decode(before, OpaqueCursor.VERIFICATION);
        Instant at = cursor == null ? Instant.EPOCH : cursor.order().toInstant(ZoneOffset.UTC);
        UUID after = cursor == null ? new UUID(0, 0) : cursor.publicId();
        List<QueueRow> rows = requestRepository.pendingQueue(at, after, Limit.of(size + 1));
        boolean more = rows.size() > size;
        List<QueueRow> page = more ? rows.subList(0, size) : rows;
        String next = null;
        if (more) {
            QueueRow last = page.get(page.size() - 1);
            next = OpaqueCursor.encode(OpaqueCursor.VERIFICATION, LocalDateTime.ofInstant(last.createdAt(), ZoneOffset.UTC), last.id());
        }
        return new CursorPageDto<>(page.stream().map(r -> new AdminVerificationRequestDto(r.id(),
                new AdminVerificationRequestDto.Community(r.slug(), r.name(), r.city(), r.memberCount()),
                r.requesterUsername(), r.reason(), r.link(), r.createdAt())).toList(), next);
    }

    @Transactional
    public void approve(UserAccount actor, UUID requestId) {
        requireAdmin(actor);
        // Same lock order as rename/transfer (community first, then the request), so they cannot deadlock
        Long communityId = requestRepository.findCommunityIdByPublicId(requestId)
                .orElseThrow(() -> new NotFoundException(MessageKey.of("request.notFound")));
        Community community = communityRepository.lockById(communityId).orElseThrow(() -> new NotFoundException(NOT_FOUND));
        CommunityVerificationRequest request = lockPending(requestId);
        close(request, VerificationStatus.APPROVED, actor, null);
        community.setVerifiedAt(Instant.now());
        communityRepository.save(community);
        audit(actor.getId(), AdminAction.COMMUNITY_VERIFIED, community, null);
    }

    @Transactional
    public void reject(UserAccount actor, UUID requestId, String note) {
        requireAdmin(actor);
        CommunityVerificationRequest request = lockPending(requestId);
        Community community = communityRepository.findById(request.getCommunityId()).orElseThrow(() -> new NotFoundException(NOT_FOUND));
        String text = note.strip();
        close(request, VerificationStatus.REJECTED, actor, text);
        audit(actor.getId(), AdminAction.COMMUNITY_VERIFY_REJECTED, community, text);
    }

    /** Takes the seal away by hand, e.g. one granted by mistake. */
    @Transactional
    public void unverify(UserAccount actor, String slug) {
        requireAdmin(actor);
        Long id = communityRepository.findIdBySlug(slug).orElseThrow(() -> new NotFoundException(NOT_FOUND));
        Community community = communityRepository.lockById(id).orElseThrow(() -> new NotFoundException(NOT_FOUND));
        if (community.getVerifiedAt() == null) {
            throw new ConflictException(MessageKey.of("community.verification.notVerified"));
        }
        community.setVerifiedAt(null);
        communityRepository.save(community);
        audit(actor.getId(), AdminAction.COMMUNITY_UNVERIFIED, community, null);
    }

    // ---- Internals ----

    /**
     * The community's id if the caller is its owner (not banned). Someone who cannot see the community gets the same
     * 404 as for a missing one; someone who sees it but is not the owner, 403.
     */
    private Long requireOwner(String slug, UserAccount user) {
        Long communityId = communityRepository.findIdBySlug(slug).orElseThrow(() -> new NotFoundException(NOT_FOUND));
        CommunityMember member = memberRepository.findByCommunityIdAndUserAccountId(communityId, user.getId())
                .filter(m -> m.getStatus() != MemberStatus.BANNED).orElse(null);
        if (member == null) {
            if (communityRepository.isPublic(communityId)) {
                throw new ForbiddenException(MessageKey.of("community.verification.ownerOnly"));
            }
            throw new NotFoundException(NOT_FOUND);
        }
        if (member.getRole() != CommunityRole.OWNER) {
            throw new ForbiddenException(MessageKey.of("community.verification.ownerOnly"));
        }
        return communityId;
    }

    private Instant cooldownEnd(Long communityId) {
        return requestRepository.lastRejectionAt(communityId)
                .map(at -> at.plus(Duration.ofDays(properties.getRequestCooldownDays()))).orElse(null);
    }

    private CommunityVerificationRequest lockPending(UUID requestId) {
        CommunityVerificationRequest request = requestRepository.lockByPublicId(requestId)
                .orElseThrow(() -> new NotFoundException(MessageKey.of("request.notFound")));
        if (request.getStatus() != VerificationStatus.PENDING) {
            throw new ConflictException(MessageKey.of("community.verification.resolved"));
        }
        return request;
    }

    private void close(CommunityVerificationRequest request, VerificationStatus status, UserAccount actor, String note) {
        request.setStatus(status);
        request.setResolvedById(actor.getId());
        request.setResolvedAt(Instant.now());
        request.setResolutionNote(note);
        requestRepository.save(request);
    }

    private void audit(Long actorId, AdminAction action, Community community, String note) {
        AdminAuditLog entry = new AdminAuditLog();
        entry.setActorId(actorId);
        entry.setAction(action);
        entry.setTargetType(ReportTargetType.COMMUNITY);
        entry.setTargetPublicId(community.getPublicId());
        entry.setNote(note);
        auditLog.save(entry);
    }

    private static void requireAdmin(UserAccount actor) {
        if (actor == null || actor.getRole() != UserAccountRole.ADMIN) {
            throw new ForbiddenException(MessageKey.of("error.forbiddenShort"));
        }
    }

    private VerificationRequestDto toDto(CommunityVerificationRequest r) {
        Instant again = r.getStatus() == VerificationStatus.REJECTED && r.getResolvedAt() != null
                ? r.getResolvedAt().plus(Duration.ofDays(properties.getRequestCooldownDays())) : null;
        return new VerificationRequestDto(r.getStatus(), r.getReason(), r.getLink(), r.getResolutionNote(),
                r.getCreatedAt(), r.getResolvedAt(), again);
    }
}
