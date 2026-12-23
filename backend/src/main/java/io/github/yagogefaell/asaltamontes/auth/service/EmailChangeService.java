package io.github.yagogefaell.asaltamontes.auth.service;

import java.util.Map;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.yagogefaell.asaltamontes.auth.domain.AccountTokenPurpose;
import io.github.yagogefaell.asaltamontes.common.exceptions.BadRequestException;
import io.github.yagogefaell.asaltamontes.common.exceptions.ConflictException;
import io.github.yagogefaell.asaltamontes.common.exceptions.ForbiddenException;
import io.github.yagogefaell.asaltamontes.common.exceptions.MultipleFieldConflictException;
import io.github.yagogefaell.asaltamontes.common.i18n.MessageKey;
import io.github.yagogefaell.asaltamontes.infrastructure.mail.MailProperties;
import io.github.yagogefaell.asaltamontes.infrastructure.mail.MailSender;
import io.github.yagogefaell.asaltamontes.infrastructure.ratelimit.UserActionLimiter;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import io.github.yagogefaell.asaltamontes.user.repository.UserAccountRepository;
import lombok.RequiredArgsConstructor;

/**
 * Change of email (T24b, BUG-042): asks for the current password, keeps the new address pending (the token's payload) and
 * only applies it when the link sent to the NEW address is used. The old address is warned twice.
 */
@Service
@RequiredArgsConstructor
public class EmailChangeService {

    private final AccountTokenService tokens;
    private final MailSender mailSender;
    private final MailProperties mailProperties;
    private final VerificationProperties verificationProperties;
    private final UserAccountRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final UserActionLimiter limiter;

    @Transactional
    public void request(UserAccount user, String rawNewEmail, String currentPassword) {
        // Counted before checking the password, so the password cannot be guessed through this endpoint
        limiter.emailChangeRequest(user.getId());

        if (user.getPassword() == null) {
            throw new ConflictException(MessageKey.of("auth.email.change.googleOnly"));
        }
        if (!passwordEncoder.matches(currentPassword, user.getPassword())) {
            throw new ForbiddenException(MessageKey.of("auth.password.wrong"));
        }
        String newEmail = rawNewEmail.trim();
        if (newEmail.equalsIgnoreCase(user.getEmail())) {
            throw MultipleFieldConflictException.of("newEmail", MessageKey.of("auth.email.change.same"));
        }
        if (userRepository.existsByEmailIgnoreCase(newEmail)) {
            throw MultipleFieldConflictException.of("newEmail", MessageKey.of("validation.email.taken"));
        }
        UserActionLimiter.EmailPermit permit = limiter.mayEmail(newEmail, false);
        if (permit == UserActionLimiter.EmailPermit.ADDRESS_LIMIT) {
            // Cannot be used to flood a third party's inbox (BUG-084)
            throw new ConflictException(MessageKey.of("auth.email.change.tooMany"));
        }
        if (permit == UserActionLimiter.EmailPermit.SILENT_LIMIT) {
            // Source or whole-app cap: same answer as when it goes out, so the cap is not revealed
            return;
        }

        String token = tokens.issue(user, AccountTokenPurpose.CHANGE_EMAIL, verificationProperties.getTokenTtl(), newEmail);
        String link = baseUrl() + "/confirm-email-change?token=" + token;
        mailSender.send(AccountEmails.confirmNewEmail(newEmail, link, verificationProperties.getTokenTtl().toHours(), AccountEmails.localeOf(user)));
        mailSender.send(AccountEmails.emailChangeRequested(user.getEmail(), AccountEmails.mask(newEmail), AccountEmails.localeOf(user)));
    }

    /** Applies the pending change. Every failure is the same 400. The new address counts as verified: the link proves it. */
    @Transactional
    public void confirm(String token) {
        AccountTokenService.Consumed consumed = tokens.consumeWithPayload(token, AccountTokenPurpose.CHANGE_EMAIL)
                .orElseThrow(EmailChangeService::invalidLink);
        String newEmail = consumed.payload();
        UserAccount user = userRepository.findById(consumed.userId()).orElseThrow(EmailChangeService::invalidLink);
        if (newEmail == null || userRepository.existsByEmailIgnoreCase(newEmail)) {
            throw invalidLink();
        }

        String oldEmail = user.getEmail();
        user.setEmail(newEmail);
        user.setIsVerified(true);
        try {
            userRepository.flush();
        } catch (DataIntegrityViolationException e) {
            throw invalidLink(); // Someone took the address between the check and now
        }
        // Links sent to the old mailbox must not outlive the address
        tokens.invalidate(user.getId(), AccountTokenPurpose.RESET_PASSWORD);
        tokens.invalidate(user.getId(), AccountTokenPurpose.VERIFY_EMAIL);

        mailSender.send(AccountEmails.emailChanged(oldEmail, AccountEmails.mask(newEmail), AccountEmails.localeOf(user)));
    }

    private static BadRequestException invalidLink() {
        return new BadRequestException(MessageKey.of("auth.link.invalid"));
    }

    private String baseUrl() {
        String url = mailProperties.getAppBaseUrl();
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }
}
