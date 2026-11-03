package io.github.yagogefaell.asaltamontes.auth.service;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken;

import io.github.yagogefaell.asaltamontes.admin.domain.AdminAction;
import io.github.yagogefaell.asaltamontes.admin.domain.AdminAuditLog;
import io.github.yagogefaell.asaltamontes.admin.repository.AdminAuditLogRepository;
import io.github.yagogefaell.asaltamontes.auth.domain.AccountTokenPurpose;
import io.github.yagogefaell.asaltamontes.auth.dto.AccountDeletionDto;
import io.github.yagogefaell.asaltamontes.auth.dto.DeleteAccountRequest;
import io.github.yagogefaell.asaltamontes.auth.repository.RefreshSessionRepository;
import io.github.yagogefaell.asaltamontes.common.exceptions.ConflictException;
import io.github.yagogefaell.asaltamontes.common.exceptions.ForbiddenException;
import io.github.yagogefaell.asaltamontes.common.exceptions.InvalidTokenException;
import io.github.yagogefaell.asaltamontes.infrastructure.google.GoogleAuthService;
import io.github.yagogefaell.asaltamontes.infrastructure.google.GoogleTokenVerifier;
import io.github.yagogefaell.asaltamontes.infrastructure.mail.MailSender;
import io.github.yagogefaell.asaltamontes.infrastructure.ratelimit.UserActionLimiter;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccountRole;
import io.github.yagogefaell.asaltamontes.user.repository.UserAccountRepository;
import lombok.RequiredArgsConstructor;

/**
 * Deleting an account (T24c, D-025): she confirms with her password (Google-only accounts re-authenticate with Google),
 * the account is deactivated and hidden, her sessions die and, after the grace period, {@code AccountPurgeService}
 * anonymises it for good. Logging in again within the grace period recovers it. Extends {@link AuthService} (D-012):
 * the login code only calls {@link #recoverIfPending}.
 */
@Service
@RequiredArgsConstructor
public class AccountDeletionService {

    /** The same answer whichever way the confirmation failed. */
    static final String REAUTH_FAILED = "No hemos podido confirmar que seas tú";
    private static final long GOOGLE_REAUTH_MAX_AGE_SECONDS = 300;
    private static final long GOOGLE_REAUTH_CLOCK_SKEW_SECONDS = 60;
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d 'de' MMMM 'de' yyyy", Locale.forLanguageTag("es"));

    private final UserAccountRepository userRepository;
    private final RefreshSessionRepository refreshSessions;
    private final AccountTokenService tokens;
    private final PasswordEncoder passwordEncoder;
    private final UserActionLimiter limiter;
    private final GoogleAuthService googleAuthService;
    private final GoogleTokenVerifier googleTokenVerifier;
    private final MailSender mailSender;
    private final AdminAuditLogRepository auditLog;
    private final AccountDeletionProperties properties;

    @Transactional
    public AccountDeletionDto request(UserAccount principal, DeleteAccountRequest request) {
        // Counted before checking the confirmation, so it cannot be used to guess the password
        limiter.accountDeletion(principal.getId());
        UserAccount user = userRepository.findById(principal.getId()).orElseThrow(() -> new ForbiddenException(REAUTH_FAILED));
        confirm(user, request);

        if (user.getRole() == UserAccountRole.ADMIN
                && userRepository.countByRoleAndDeletionRequestedAtIsNullAndDeletedAtIsNull(UserAccountRole.ADMIN) <= 1) {
            throw new ConflictException("Eres la única administradora: nombra a otra antes de eliminar tu cuenta");
        }

        LocalDateTime now = LocalDateTime.now();
        // Only the request that flips the row does the rest; a repeated one just answers the date again
        if (userRepository.requestDeletion(user.getId(), now) == 1) {
            refreshSessions.revokeAllByUserId(user.getId(), now);
            // A link in her mailbox must not outlive the decision (it could re-verify or move the account)
            for (AccountTokenPurpose purpose : AccountTokenPurpose.values()) {
                tokens.invalidate(user.getId(), purpose);
            }
            audit(AdminAction.ACCOUNT_DELETION_REQUESTED, user.getId(), user.getId());
            LocalDateTime scheduled = now.plus(properties.getGracePeriod());
            mailSender.send(AccountEmails.accountDeletionRequested(user.getEmail(), DATE.format(scheduled), properties.getGracePeriod().toDays()));
            return new AccountDeletionDto(toInstant(scheduled));
        }
        LocalDateTime requested = userRepository.findDeletionRequestedAt(user.getId()).orElse(now);
        return new AccountDeletionDto(toInstant(requested.plus(properties.getGracePeriod())));
    }

    /**
     * Called by the login flows after the credentials were accepted. Clears a pending deletion if the grace period has not
     * ended. Returns whether she may log in: false for a purged account or one whose grace period is over (the purge is
     * about to run); the caller answers like for a wrong password.
     */
    @Transactional
    public boolean recoverIfPending(UserAccount user) {
        if (user.getDeletedAt() != null) {
            return false;
        }
        if (user.getDeletionRequestedAt() == null) {
            return true;
        }
        LocalDateTime cutoff = LocalDateTime.now().minus(properties.getGracePeriod());
        if (userRepository.cancelDeletion(user.getId(), cutoff) == 1) {
            audit(AdminAction.ACCOUNT_RECOVERED, user.getId(), user.getId());
            mailSender.send(AccountEmails.accountRecovered(user.getEmail()));
            return true;
        }
        // Nothing changed: recovered by another login a moment ago (fine), or too late (not fine)
        return userRepository.findDeletionRequestedAt(user.getId()).isEmpty() && !userRepository.isPurged(user.getId());
    }

    private void confirm(UserAccount user, DeleteAccountRequest request) {
        if (user.getPassword() != null) {
            if (request == null || request.password() == null || request.password().isEmpty()
                    || !passwordEncoder.matches(request.password(), user.getPassword())) {
                throw new ForbiddenException(REAUTH_FAILED);
            }
            return;
        }
        // Google-only: a code exchanged just now proves she controls the Google account (recent re-authentication)
        if (request == null || request.googleCode() == null || request.googleCode().isBlank()) {
            throw new ForbiddenException(REAUTH_FAILED);
        }
        GoogleIdToken.Payload payload;
        try {
            payload = googleTokenVerifier.verify(googleAuthService.exchangeCodeForIdToken(request.googleCode()));
        } catch (InvalidTokenException e) {
            throw new ForbiddenException(REAUTH_FAILED);
        }
        if (!Boolean.TRUE.equals(payload.getEmailVerified()) || payload.getEmail() == null
                || !payload.getEmail().equalsIgnoreCase(user.getEmail()) || !isRecent(payload)) {
            throw new ForbiddenException(REAUTH_FAILED);
        }
    }

    /**
     * The token was issued a moment ago AND Google says she typed her credentials recently ({@code auth_time}).
     * {@code iat} alone proves nothing: the code is exchanged right away even if the Google session is old. A token
     * without {@code auth_time} is refused (BUG-87).
     */
    private static boolean isRecent(GoogleIdToken.Payload payload) {
        long now = Instant.now().getEpochSecond();
        return withinWindow(payload.getIssuedAtTimeSeconds(), now)
                && payload.get("auth_time") instanceof Number authTime && withinWindow(authTime.longValue(), now);
    }

    /** {@code now - 300 <= t <= now + 60}: recent, and not in the future beyond a small clock skew. */
    private static boolean withinWindow(Long seconds, long now) {
        return seconds != null && seconds >= now - GOOGLE_REAUTH_MAX_AGE_SECONDS && seconds <= now + GOOGLE_REAUTH_CLOCK_SKEW_SECONDS;
    }

    private void audit(AdminAction action, Long actorId, Long targetUserId) {
        AdminAuditLog entry = new AdminAuditLog();
        entry.setActorId(actorId);
        entry.setAction(action);
        entry.setTargetUserId(targetUserId);
        auditLog.save(entry);
    }

    private static Instant toInstant(LocalDateTime local) {
        return local.atZone(ZoneId.systemDefault()).toInstant();
    }
}
