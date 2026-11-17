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

    PushChannel channel();

    /** Without credentials a sender is off: the dispatcher skips it and the app works as before. */
    boolean isEnabled();

    Result send(PushTarget target, PushMessage message);
}
