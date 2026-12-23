package io.github.yagogefaell.asaltamontes.auth.service;

import java.time.LocalDateTime;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.yagogefaell.asaltamontes.auth.domain.AccountTokenPurpose;
import io.github.yagogefaell.asaltamontes.auth.repository.RefreshSessionRepository;
import io.github.yagogefaell.asaltamontes.common.exceptions.BadRequestException;
import io.github.yagogefaell.asaltamontes.common.exceptions.ConflictException;
import io.github.yagogefaell.asaltamontes.common.i18n.MessageKey;
import io.github.yagogefaell.asaltamontes.infrastructure.mail.MailProperties;
import io.github.yagogefaell.asaltamontes.infrastructure.mail.MailSender;
import io.github.yagogefaell.asaltamontes.infrastructure.mail.OutgoingEmail;
import io.github.yagogefaell.asaltamontes.infrastructure.ratelimit.UserActionLimiter;
import io.github.yagogefaell.asaltamontes.push.repository.PushDeviceRepository;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import io.github.yagogefaell.asaltamontes.user.repository.UserAccountRepository;
import lombok.RequiredArgsConstructor;

/** Verification of the email address (T24a, BUG-025): sends the link and consumes it. */
@Service
@RequiredArgsConstructor
public class EmailVerificationService {

    private static final Logger log = LoggerFactory.getLogger(EmailVerificationService.class);

    private final AccountTokenService tokens;
    private final MailSender mailSender;
    private final MailProperties mailProperties;
    private final VerificationProperties properties;
    private final UserAccountRepository userRepository;
    private final UserActionLimiter limiter;
    private final RefreshSessionRepository refreshSessions;
    private final PushDeviceRepository pushDevices;

    /** Sends the verification link. Never throws: registration must not fail because the email did not go out. */
    public void sendVerificationEmail(UserAccount user) {
        send(user, true);
    }

    private void send(UserAccount user, boolean anonymous) {
        try {
            if (Boolean.TRUE.equals(user.getIsVerified())) {
                return;
            }
            if (limiter.mayEmail(user.getEmail(), anonymous) != UserActionLimiter.EmailPermit.ALLOWED) {
                return;
            }
            String token = tokens.issue(user, AccountTokenPurpose.VERIFY_EMAIL, properties.getTokenTtl());
            String link = baseUrl() + "/verify-email?token=" + token;
            mailSender.send(AccountEmails.verifyEmail(user.getEmail(), link, properties.getTokenTtl().toHours(), AccountEmails.localeOf(user)));
        } catch (RuntimeException e) {
            log.warn("Could not prepare the verification email for user {}: {}", user.getId(), e.getClass().getSimpleName());
        }
    }

    /** "Resend" from the banner: limited per user (cooldown and hourly cap). */
    public void resend(UserAccount user) {
        if (Boolean.TRUE.equals(user.getIsVerified())) {
            throw new ConflictException(MessageKey.of("auth.email.alreadyVerified"));
        }
        limiter.verificationEmail(user.getId());
        send(user, false);
    }

    /** Uses the token of the link. Unknown, used, replaced or expired tokens all fail the same way. */
    @Transactional
    public void verify(String token) {
        Long userId = tokens.consume(token, AccountTokenPurpose.VERIFY_EMAIL)
                .orElseThrow(() -> new BadRequestException(MessageKey.of("auth.link.invalid")));
        userRepository.findById(userId).ifPresent(user -> user.setIsVerified(true));
    }

    /**
     * BUG-083, option A (D-044): anyone can sign up with an address that is not hers, so an unverified account with a
     * password may have been made by someone else. Google has just proven the address belongs to whoever is logging
     * in: the account becomes hers, verified and without that password (she can create one with T24g or «olvidé mi
     * contraseña»), and everything the other person may still hold goes: sessions, push devices and pending account
     * links (a change of email to an address of theirs, above all). Verified accounts and Google-only accounts do not
     * change. Runs inside the transaction of {@code AuthService.googleLogin}, before the new session is issued.
     *
     * @return whether the account was claimed
     */
    @Transactional
    public boolean claimWithGoogle(UserAccount user) {
        if (Boolean.TRUE.equals(user.getIsVerified()) || user.getPassword() == null || user.isStaff()) {
            return false;
        }
        // The database decides, not the entity in memory (it may be detached, or stale against a login at the same time)
        if (userRepository.claimUnverified(user.getId()) != 1) {
            return false;
        }
        refreshSessions.revokeAllByUserId(user.getId(), LocalDateTime.now());
        pushDevices.deleteAllOf(user.getId());
        for (AccountTokenPurpose purpose : AccountTokenPurpose.values()) {
            tokens.invalidate(user.getId(), purpose);
        }
        // To the address Google has just proven: if she had signed up in good faith, she learns why her password is gone
        mailSender.send(AccountEmails.accountClaimedWithGoogle(user.getEmail(), AccountEmails.localeOf(user)));
        // Never the address: the id is enough to follow it in the logs
        log.info("Unverified account {} claimed through Google: password removed, sessions revoked", user.getId());
        return true;
    }

    private String baseUrl() {
        String url = mailProperties.getAppBaseUrl();
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }
}
