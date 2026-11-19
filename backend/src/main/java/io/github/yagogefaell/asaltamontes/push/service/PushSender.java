package io.github.yagogefaell.asaltamontes.push.service;

import io.github.yagogefaell.asaltamontes.push.domain.PushChannel;

/**
 * Delivers a push notification through one channel (D-035, D-040). The dispatcher picks the sender by the channel of the
 * device; a new channel (Expo, T43) is one more implementation, nothing else changes. Implementations must not throw for
 * what a push service answers (that is a {@link Result}) and must never log tokens, keys or content.
 */
public interface PushSender {

    /** What happened to one delivery. */
    enum Result {
        /** The push service accepted it. */
        DELIVERED,
        /** The device is gone for good (unsubscribed, expired, or not a valid endpoint): the dispatcher deletes it. */
        GONE,
        /** Not delivered now (rate limit, server error, network, rejected payload): logged, never retried in a loop. */
        FAILED
    }

    /**
     * What happened and why (T49c): the {@link Result} plus, when a push service answered, its HTTP status, the push
     * service (one of the known domains, never the endpoint) and the short {@code reason} of its response body.
     * {@code status} is 0 when nothing was answered (no connection, refused before connecting).
     */
    record Outcome(Result result, int status, String service, String reason) {
        public static Outcome of(Result result) {
            return new Outcome(result, 0, null, null);
        }
    }

    PushChannel channel();

    /** Without credentials a sender is off: the dispatcher skips it and the app works as before. */
    boolean isEnabled();

    Result send(PushTarget target, PushMessage message);

    /** Same as {@link #send} with the detail used for logs, metrics and the test notice. Senders override it. */
    default Outcome deliver(PushTarget target, PushMessage message) {
        return Outcome.of(send(target, message));
    }
}
