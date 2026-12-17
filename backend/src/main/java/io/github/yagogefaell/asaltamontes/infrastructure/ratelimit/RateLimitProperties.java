package io.github.yagogefaell.asaltamontes.infrastructure.ratelimit;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import lombok.Getter;
import lombok.Setter;

/** Requests per minute allowed on the authentication endpoints (asaltamontes.rate-limit.*). */
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "asaltamontes.rate-limit")
public class RateLimitProperties {

    private boolean enabled = true;
    /** Per IP: every login attempt counts. */
    private int loginPerMinute = 5;
    /**
     * Per username: only failed logins count (BUG-175), and the cap is well above loginPerMinute, so a single IP
     * (or IPv6 /64) cannot keep someone else's account locked; it still slows down guessing spread over many IPs.
     */
    private int loginFailuresPerUsernamePerMinute = 20;
    /** Per IP. */
    private int registerPerMinute = 3;
    /**
     * IPv6: every per-IP limit of the authentication endpoints and the per-IP email cap also apply to the whole /48, with
     * the limit multiplied by this (BUG-178), so rotating /64s inside one allocation does not multiply the attempts.
     * Generous on purpose: mobile carriers hand out /64s of one /48 to many subscribers, so filling the /48 must take
     * that many /64s, not one noisy neighbour (whose own /64 is capped first).
     */
    private int ipv6Slash48Factor = 16;
    /** Per IP. */
    private int refreshPerMinute = 30;
    /** Per IP: POST /auth/google, where a new email gets a sign-up token (T25a). POST /auth/google/complete, which redeems the invitation, uses registerPerMinute (BUG-112). */
    private int googlePerMinute = 10;
    /** Per user (not per IP: behind the proxy every IP looks the same), for POST /api/notifications/read. */
    private int notificationsReadPerMinute = 60;
    /** Per user: registering and removing push devices by token (T42a). */
    private int pushDevicesPerMinute = 20;
    /** Per user: test notices to her own devices (T49c); each one is a real call to the push service. */
    private int pushTestsPerMinute = 3;
    /** Per user: PATCH of events (T18). */
    private int eventEditsPerHour = 30;
    /** Per user: events created (T57a: any member can now fill a community's listing). */
    private int eventsCreatedPerDay = 20;
    /** Per user: groups created (T18). */
    private int groupsCreatedPerDay = 10;
    /** Per user: calls that add members to a manual group, each one notifying the new members (BUG-071). */
    private int groupMemberAddsPerHour = 60;
    /** Per user: changes of "Solo la moderación puede escribir" (T37), each one a system message to the whole chat. */
    private int chatWriteModeChangesPerHour = 20;
    /** Per user: follows (T18). */
    private int followsPerHour = 100;
    /**
     * Per user: messages sent over the chat socket to any chat (BUG-189). One per second on average: far above what
     * somebody types, even in quick bursts of short lines, but it stops a script from flooding a group or community.
     */
    private int chatMessagesPerMinute = 60;
    /** Per user: messages in event chats, where each one reaches every attendee (T21). */
    private int eventMessagesPerMinute = 20;
    /** Per user: posts created (T22a). */
    private int postsPerDay = 20;
    /** Per user: likes and unlikes (T22a2). */
    private int postLikesPerHour = 200;
    /** Per IP: POST /auth/verify-email (T24a). */
    private int verifyEmailPerMinute = 10;
    /** Per user: verification emails requested with "Resend" (T24a). */
    private int verificationEmailsPerHour = 5;
    /** Per IP: POST /auth/forgot-password and /auth/reset-password (T24b). */
    private int passwordResetPerMinute = 5;
    /** Per email address asked for in "forgot my password", whether or not it exists (T24b). */
    private int passwordResetRequestsPerHour = 3;
    /** Per user: email-change requests, each one checking the password (T24b). */
    private int emailChangeRequestsPerHour = 5;
    /** Per destination address: account emails (verification, reset, change) we are willing to send, so we cannot be used to flood someone (BUG-084). */
    private int emailsPerAddressPerHour = 3;
    private int emailsPerAddressPerDay = 6;
    /** Whole app: account emails (verification, reset, change) sent per day, whoever asks; protects the reputation and quota of the sending domain (BUG-084). */
    private int emailsGlobalPerDay = 500;
    /** Part of the global cap that anonymous requests (registration) cannot use, so logged-in users can still resend or change email. */
    private int emailsGlobalReservedForUsersPerDay = 100;
    /** Per client IP (/64 for IPv6): verification and email-change emails per day, so one source cannot exhaust the global cap. */
    private int emailsPerIpPerDay = 20;
    /** Per user: reports filed (T23b). */
    private int reportsPerDay = 20;
    /** Per user: comments written (T22a2). */
    private int postCommentsPerHour = 60;
    /** Per user: downloads of her own data (T24d); every attempt counts. */
    private int dataExportsPerDay = 2;
    /** Per user: account-deletion requests, each one checking the password or Google (T24c); every attempt counts. */
    private int accountDeletionRequestsPerHour = 5;
    /** Per user: starts of the Google re-authentication that confirms an account deletion (T24e). */
    private int googleReauthStartsPerHour = 10;
    /** Per user: «Crear contraseña» of a Google-only account, each one checking Google (T24g); every attempt counts. */
    private int passwordCreationsPerHour = 5;
    /** Per user: requests for the community seal (T33); every attempt counts. */
    private int verificationRequestsPerDay = 3;

    /** Per user: feedback sent from the app (T25d); every attempt counts. */
    private int feedbackPerDay = 10;

    /** Per user: reads of recommendations (T32), the most expensive queries of the API. */
    private int recommendationsPerMinute = 30;

    /** T60a: reads of a public event (API or link page) per IP, without a session. */
    private int publicEventReadsPerMinute = 60;
}
