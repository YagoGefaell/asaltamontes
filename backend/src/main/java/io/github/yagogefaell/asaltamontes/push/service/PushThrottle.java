package io.github.yagogefaell.asaltamontes.push.service;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;

/**
 * At most one push per user and conversation every {@link #COMMUNITY_INTERVAL}, for the chats of communities (T42b): a
 * busy community chat would otherwise buzz every member phone on each message. In memory: the app runs in a single
 * instance (D-007) and losing the state at a restart only allows one extra push.
 */
@Component
public class PushThrottle {

    public static final Duration COMMUNITY_INTERVAL = Duration.ofMinutes(5);
    private static final int CLEAN_AT = 20_000;

    private record Key(Long userId, UUID conversationId) {
    }

    private final ConcurrentHashMap<Key, Instant> last = new ConcurrentHashMap<>();

    /** True (and remembered) when {@code userId} has not been pushed about this conversation within the interval. */
    public boolean tryAcquire(Long userId, UUID conversationId, Instant now) {
        if (last.size() > CLEAN_AT) {
            last.values().removeIf(at -> at.plus(COMMUNITY_INTERVAL).isBefore(now));
        }
        boolean[] acquired = {false};
        last.compute(new Key(userId, conversationId), (key, previous) -> {
            if (previous == null || !previous.plus(COMMUNITY_INTERVAL).isAfter(now)) {
                acquired[0] = true;
                return now;
            }
            return previous;
        });
        return acquired[0];
    }
}
