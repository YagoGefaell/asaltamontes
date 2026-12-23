package io.github.yagogefaell.asaltamontes.auth.service;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;


import io.github.yagogefaell.asaltamontes.common.i18n.MessageKey;
import io.github.yagogefaell.asaltamontes.admin.domain.AdminAction;
import io.github.yagogefaell.asaltamontes.admin.domain.AdminAuditLog;
import io.github.yagogefaell.asaltamontes.admin.repository.AdminAuditLogRepository;
import io.github.yagogefaell.asaltamontes.auth.domain.AccountTokenPurpose;
import io.github.yagogefaell.asaltamontes.auth.dto.AccountDeletionDto;
import io.github.yagogefaell.asaltamontes.auth.dto.DeleteAccountRequest;
import io.github.yagogefaell.asaltamontes.auth.dto.GoogleReauthStartDto;
import io.github.yagogefaell.asaltamontes.auth.repository.RefreshSessionRepository;
import io.github.yagogefaell.asaltamontes.common.exceptions.ConflictException;
import io.github.yagogefaell.asaltamontes.common.exceptions.ForbiddenException;
import io.github.yagogefaell.asaltamontes.common.exceptions.InvalidTokenException;
import io.github.yagogefaell.asaltamontes.common.i18n.ServerMessages;
import io.github.yagogefaell.asaltamontes.infrastructure.mail.MailSender;
import io.github.yagogefaell.asaltamontes.infrastructure.ratelimit.UserActionLimiter;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccountRole;
import io.github.yagogefaell.asaltamontes.user.repository.UserAccountRepository;
import io.github.yagogefaell.asaltamontes.user.service.AccountDeactivated;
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

    private final UserAccountRepository userRepository;
    private final RefreshSessionRepository refreshSessions;
    private final AccountTokenService tokens;
    private final PasswordEncoder passwordEncoder;
    private final UserActionLimiter limiter;
    private final GoogleReauthService googleReauth;
    private final MailSender mailSender;
    private final AdminAuditLogRepository auditLog;
    private final AccountDeletionProperties properties;
    private final PlatformTransactionManager txManager;
    private final ApplicationEventPublisher eventPublisher;

    /** Starts the Google confirmation (T24e). Only for accounts that have no password: with one, that is how she confirms. */
    @Transactional
    public GoogleReauthStartDto startGoogleReauth(UserAccount principal) {
        UserAccount user = userRepository.findById(principal.getId()).orElseThrow(() -> new ForbiddenException(REAUTH_FAILED));
        if (user.getPassword() != null) {
            throw new ConflictException(MessageKey.of("account.delete.usePassword"));
        }
        return googleReauth.start(user);
    }

    /**
     * Not transactional on purpose: the confirmation may call Google (code exchange, certificates) and must not hold a
     * database connection while it waits (as the login does, BUG-91). Only the deactivation runs in a transaction.
     */
    public AccountDeletionDto request(UserAccount principal, DeleteAccountRequest request) {
        // Counted before checking the confirmation, so it cannot be used to guess the password
        limiter.accountDeletion(principal.getId());
        UserAccount user = userRepository.findById(principal.getId()).orElseThrow(() -> new ForbiddenException(REAUTH_FAILED));
        confirm(user, request);
        return new TransactionTemplate(txManager).execute(status -> deactivate(user));
    }

    private AccountDeletionDto deactivate(UserAccount user) {
        if (user.getRole() == UserAccountRole.ADMIN
                // Locked, so two administrators deleting at the same time cannot both see the other one still active
                && userRepository.lockActiveAdminIds().size() <= 1) {
            throw new ConflictException(MessageKey.of("account.delete.lastAdmin"));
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
            // BUG-193: she leaves the events she goes to, so her place is not held while nobody sees her
            eventPublisher.publishEvent(new AccountDeactivated(user.getId()));
            LocalDateTime scheduled = now.plus(properties.getGracePeriod());
            Locale locale = AccountEmails.localeOf(user);
            // The date in her language: «12 de enero de 2027», «12 January 2027» (T131c)
            String date = DateTimeFormatter.ofPattern(ServerMessages.get(locale, "mail.date"), locale).format(scheduled);
            mailSender.send(AccountEmails.accountDeletionRequested(user.getEmail(), date, properties.getGracePeriod().toDays(), locale));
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
            mailSender.send(AccountEmails.accountRecovered(user.getEmail(), AccountEmails.localeOf(user)));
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
        // Google-only: a re-authentication started by the backend (T24e): fresh login, one-use nonce, same account
        googleReauth.verify(user, request == null ? null : request.googleCode());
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
