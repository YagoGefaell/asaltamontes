package io.github.yagogefaell.asaltamontes.infrastructure.ratelimit;

import java.time.Duration;

import org.springframework.stereotype.Component;

import io.github.yagogefaell.asaltamontes.common.exceptions.TooManyRequestsException;
import io.github.yagogefaell.asaltamontes.common.i18n.MessageKey;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Per-user limits on actions that can be abused once authenticated (T18): edits of events, groups created, follows, messages in community chats.
 * Per user and not per IP (behind the proxy every request shares one address). The generous limits are properties;
 * going over answers 429 with {@code Retry-After}. Every attempt counts, also the ones that end in an error.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class UserActionLimiter {

    private static final Duration MINUTE = Duration.ofMinutes(1);
    private static final Duration HOUR = Duration.ofHours(1);
    private static final Duration DAY = Duration.ofDays(1);

    private final RateLimiter rateLimiter;
    private final RateLimitProperties properties;

    public void eventEdit(Long userId) {
        check("event-edit", userId, properties.getEventEditsPerHour(), HOUR);
    }

    public void eventCreate(Long userId) {
        check("event-create", userId, properties.getEventsCreatedPerDay(), DAY);
    }

    public void groupCreate(Long userId) {
        check("group-create", userId, properties.getGroupsCreatedPerDay(), DAY);
    }

    public void groupMemberAdd(Long userId) {
        check("group-member-add", userId, properties.getGroupMemberAddsPerHour(), HOUR);
    }

    public void chatWriteMode(Long userId) {
        check("chat-write-mode", userId, properties.getChatWriteModeChangesPerHour(), HOUR);
    }

    public void follow(Long userId) {
        check("follow", userId, properties.getFollowsPerHour(), HOUR);
    }

    /**
     * Every message sent over the chat socket, whatever the chat (BUG-189): each one is written, fans out to every
     * participant and may trigger pushes. Event chats also have their own, lower limit.
     */
    public void chatMessage(Long userId) {
        check("chat-message", userId, properties.getChatMessagesPerMinute(), MINUTE);
    }

    public void eventMessage(Long userId) {
        check("event-message", userId, properties.getEventMessagesPerMinute(), MINUTE);
    }

    public void postCreate(Long userId) {
        check("post-create", userId, properties.getPostsPerDay(), DAY);
    }

    public void postLike(Long userId) {
        check("post-like", userId, properties.getPostLikesPerHour(), HOUR);
    }

    public void postComment(Long userId) {
        check("post-comment", userId, properties.getPostCommentsPerHour(), HOUR);
    }

    public void reportCreate(Long userId) {
        check("report-create", userId, properties.getReportsPerDay(), DAY);
    }

    /** Recommendations (T32): the heaviest reads of the API, so they have their own limit per minute. */
    public void recommendations(Long userId) {
        check("recommendations", userId, properties.getRecommendationsPerMinute(), MINUTE);
    }

    /** "Download my data" (T24d): heavy to build and full of personal data, so a couple per day. */
    public void dataExport(Long userId) {
        check("data-export", userId, properties.getDataExportsPerDay(), DAY);
    }

    /** "Delete my account" (T24c): it checks the password, so it must not allow guessing it; every attempt counts. */
    public void accountDeletion(Long userId) {
        check("account-deletion", userId, properties.getAccountDeletionRequestsPerHour(), HOUR);
    }

    /** Starts of the Google re-authentication for an account deletion (T24e). */
    public void googleReauthStart(Long userId) {
        check("google-reauth-start", userId, properties.getGoogleReauthStartsPerHour(), HOUR);
    }

    /** «Crear contraseña» (T24g): it checks a Google re-authentication; every attempt counts. */
    public void passwordCreation(Long userId) {
        check("password-creation", userId, properties.getPasswordCreationsPerHour(), HOUR);
    }

    /** Requests for the "Verificada" seal of a community (T33); every attempt counts. */
    public void verificationRequest(Long userId) {
        check("verification-request", userId, properties.getVerificationRequestsPerDay(), DAY);
    }

    /** Feedback from the app (T25d); every attempt counts. */
    public void feedbackCreate(Long userId) {
        check("feedback-create", userId, properties.getFeedbackPerDay(), DAY);
    }

    /** Verification emails: one per minute (cooldown of the "Resend" button) and a cap per hour. */
    public void verificationEmail(Long userId) {
        check("verification-email-cooldown", userId, 1, MINUTE);
        check("verification-email", userId, properties.getVerificationEmailsPerHour(), HOUR);
    }

    /** "Forgot my password" for an address. Keyed on what was typed, not on whether the account exists, so the answer reveals nothing. */
    public void passwordResetRequest(String email) {
        check("password-reset", mailbox(email), properties.getPasswordResetRequestsPerHour(), HOUR);
    }

    /** Email-change requests of a logged-in user (they check the current password, so they must not allow guessing it). */
    public void emailChangeRequest(Long userId) {
        check("email-change", userId, properties.getEmailChangeRequestsPerHour(), HOUR);
    }

    /** Answer of {@link #mayEmail}. */
    public enum EmailPermit {
        ALLOWED,
        /** This destination already got its share: it is fine to say so, the caller is the one asking for it. */
        ADDRESS_LIMIT,
        /** Source (IP) or whole-app cap: never revealed, the caller answers as if the email went out. */
        SILENT_LIMIT
    }

    /**
     * Whether one more verification or email-change email may go to this address (BUG-084): a cap per hour and per day on
     * the destination, per client IP and per day for the whole app. {@code anonymous} (registration) can only use the global
     * cap up to a part of it, so logged-in users keep working when somebody drains the anonymous share.
     * Password-reset emails do not go through here, so exhausting these caps cannot block a reset.
     * The global counter is only spent by emails the other caps let through.
     */
    public EmailPermit mayEmail(String address, boolean anonymous) {
        if (!properties.isEnabled()) {
            return EmailPermit.ALLOWED;
        }
        String mailbox = mailbox(address);
        // Client value last, so the key family is "mail-to:h" / "mail-to:d" (BUG-176)
        if (rateLimiter.tryAcquire("mail-to:h:" + mailbox, properties.getEmailsPerAddressPerHour(), HOUR) != 0
                || rateLimiter.tryAcquire("mail-to:d:" + mailbox, properties.getEmailsPerAddressPerDay(), DAY) != 0) {
            return EmailPermit.ADDRESS_LIMIT;
        }
        String remoteAddr = ClientIp.current();
        String ip = ClientIp.key(remoteAddr);
        if (ip != null && rateLimiter.tryAcquire("mail-ip:key:" + ip, properties.getEmailsPerIpPerDay(), DAY) != 0) {
            return EmailPermit.SILENT_LIMIT;
        }
        // IPv6: the whole /48 too, so rotating /64s does not multiply the share (BUG-178)
        String net = ClientIp.wideKey(remoteAddr);
        if (net != null && rateLimiter.tryAcquire("mail-net:key:" + net,
                properties.getEmailsPerIpPerDay() * properties.getIpv6Slash48Factor(), DAY) != 0) {
            return EmailPermit.SILENT_LIMIT;
        }
        if (anonymous) {
            int anonymousShare = Math.max(0, properties.getEmailsGlobalPerDay() - properties.getEmailsGlobalReservedForUsersPerDay());
            if (rateLimiter.tryAcquire("mail-global-anon:d", anonymousShare, DAY) != 0) {
                warnOncePerDay("anonymous share");
                return EmailPermit.SILENT_LIMIT;
            }
        }
        if (rateLimiter.tryAcquire("mail-global:d", properties.getEmailsGlobalPerDay(), DAY) != 0) {
            warnOncePerDay("global");
            return EmailPermit.SILENT_LIMIT;
        }
        return EmailPermit.ALLOWED;
    }

    /**
     * The mailbox an address delivers to, as a rate-limit key: lower case, without a "+tag", and for Gmail without the dots
     * of the local part and with googlemail.com as gmail.com (BUG-178), because Gmail ignores both.
     */
    static String mailbox(String address) {
        String lower = address.toLowerCase(java.util.Locale.ROOT);
        int at = lower.lastIndexOf('@');
        if (at < 0) {
            return lower;
        }
        String local = lower.substring(0, at);
        String domain = lower.substring(at + 1);
        int plus = local.indexOf('+');
        if (plus >= 0) {
            local = local.substring(0, plus);
        }
        if (domain.equals("gmail.com") || domain.equals("googlemail.com")) {
            local = local.replace(".", "");
            domain = "gmail.com";
        }
        return local + "@" + domain;
    }

    private void warnOncePerDay(String which) {
        if (rateLimiter.tryAcquire("mail-global-warned:" + which, 1, DAY) == 0) {
            log.warn("Daily cap of account emails reached ({}): further verification and email-change emails are not sent until the window ends", which);
        }
    }

    /** T60a: a public event read without a session, per IP (IPv6 cut to its /64). Without a request, not limited. */
    public void publicEventRead(String ip) {
        if (ip != null) {
            check("public-event", ClientIp.key(ip), properties.getPublicEventReadsPerMinute(), MINUTE);
        }
    }

    private void check(String action, String key, int limit, Duration period) {
        if (!properties.isEnabled()) {
            return;
        }
        long retryAfter = rateLimiter.tryAcquire(action + ":key:" + key, limit, period);
        if (retryAfter > 0) {
            throw new TooManyRequestsException(MessageKey.of("error.rateLimit", String.valueOf(retryAfter)), retryAfter);
        }
    }

    private void check(String action, Long userId, int limit, Duration period) {
        if (!properties.isEnabled()) {
            return;
        }
        long retryAfter = rateLimiter.tryAcquire(action + ":user:" + userId, limit, period);
        if (retryAfter > 0) {
            throw new TooManyRequestsException(MessageKey.of("error.rateLimit", String.valueOf(retryAfter)), retryAfter);
        }
    }
}
