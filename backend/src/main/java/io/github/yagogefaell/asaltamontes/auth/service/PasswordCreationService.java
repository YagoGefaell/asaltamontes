package io.github.yagogefaell.asaltamontes.auth.service;

import java.time.LocalDateTime;
import java.util.Map;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.yagogefaell.asaltamontes.auth.domain.AccountTokenPurpose;
import io.github.yagogefaell.asaltamontes.auth.dto.CreatePasswordRequest;
import io.github.yagogefaell.asaltamontes.auth.dto.GoogleReauthStartDto;
import io.github.yagogefaell.asaltamontes.auth.repository.RefreshSessionRepository;
import io.github.yagogefaell.asaltamontes.common.exceptions.ConflictException;
import io.github.yagogefaell.asaltamontes.common.exceptions.ForbiddenException;
import io.github.yagogefaell.asaltamontes.common.exceptions.MultipleFieldConflictException;
import io.github.yagogefaell.asaltamontes.common.i18n.MessageKey;
import io.github.yagogefaell.asaltamontes.infrastructure.mail.MailSender;
import io.github.yagogefaell.asaltamontes.infrastructure.ratelimit.UserActionLimiter;
import io.github.yagogefaell.asaltamontes.push.repository.PushDeviceRepository;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import io.github.yagogefaell.asaltamontes.user.repository.UserAccountRepository;
import lombok.RequiredArgsConstructor;

/**
 * T24g (D-044): a Google-only account creates a password, so she can also log in with her username and password. Additive
 * (D-012): the proof of identity is the Google re-authentication of T24e, reused as is (backend nonce, fresh
 * {@code auth_time}, same account). Accounts that already have a password change it with T24f.
 */
@Service
@RequiredArgsConstructor
public class PasswordCreationService {

    static final String ALREADY_HAS_PASSWORD = "Tu cuenta ya tiene contraseña: cámbiala desde «Cambiar contraseña»";

    private final UserAccountRepository userRepository;
    private final GoogleReauthService googleReauth;
    private final PasswordEncoder passwordEncoder;
    private final RefreshSessionRepository refreshSessions;
    private final PushDeviceRepository pushDevices;
    private final AccountTokenService tokens;
    private final MailSender mailSender;
    private final UserActionLimiter limiter;
    private final PlatformTransactionManager txManager;

    /** The Google URL to confirm it is her. 409 if she already has a password or the flow is not configured. */
    @Transactional
    public GoogleReauthStartDto startGoogleReauth(UserAccount principal) {
        UserAccount user = load(principal);
        if (user.getPassword() != null) {
            throw new ConflictException(ALREADY_HAS_PASSWORD);
        }
        return googleReauth.start(user);
    }

    /**
     * Not transactional on purpose, like the account deletion: checking Google may call it (code exchange, certificates)
     * and must not hold a database connection meanwhile (BUG-91). Only the change runs in a transaction.
     *
     * @param keepSessionJti the refresh session making the change, which stays open; every other one is revoked
     */
    public void create(UserAccount principal, CreatePasswordRequest request, String keepSessionJti) {
        // Counted before anything is checked, so it cannot be used to probe codes
        limiter.passwordCreation(principal.getId());
        if (!request.password().equals(request.confirmPassword())) {
            throw MultipleFieldConflictException.of("confirmPassword", MessageKey.of("validation.password.mismatch"));
        }
        UserAccount user = load(principal);
        if (user.getPassword() != null) {
            throw new ConflictException(ALREADY_HAS_PASSWORD);
        }
        googleReauth.verify(user, request.googleCode());

        new TransactionTemplate(txManager).executeWithoutResult(status -> {
            // Only if it still has none: two requests at once must not both set a password
            if (userRepository.setFirstPassword(user.getId(), passwordEncoder.encode(request.password())) != 1) {
                throw new ConflictException(ALREADY_HAS_PASSWORD);
            }
            refreshSessions.revokeAllByUserIdExcept(user.getId(), keepSessionJti, LocalDateTime.now());
            // A device is not tied to a session, so all of them go (BUG-202); the one in use signs up again on its own
            pushDevices.deleteAllOf(user.getId());
            // A reset link asked for before has no password to reset; nothing else is pending for a Google-only account
            tokens.invalidate(user.getId(), AccountTokenPurpose.RESET_PASSWORD);
            mailSender.send(AccountEmails.passwordCreated(user.getEmail(), AccountEmails.localeOf(user)));
        });
    }

    private UserAccount load(UserAccount principal) {
        return userRepository.findById(principal.getId()).orElseThrow(() -> new ForbiddenException(GoogleReauthService.REAUTH_FAILED));
    }
}
