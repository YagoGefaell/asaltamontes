package io.github.yagogefaell.asaltamontes.infrastructure.ratelimit;

import java.time.Clock;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

import org.springframework.stereotype.Component;

/**
 * In-memory fixed-window counter per key. Enough for a single backend instance (D-007); with several
 * instances it would move to Redis.
 */
@Component
public class RateLimiter {

    private static final int CLEANUP_THRESHOLD = 10_000;
    /** Minimum time between two sweeps, so live windows above the threshold do not cost O(n) per request. */
    private static final long CLEANUP_INTERVAL_MILLIS = Duration.ofSeconds(30).toMillis();

    private final Map<String, Window> windows = new ConcurrentHashMap<>();
    private final AtomicLong nextCleanupAt = new AtomicLong(Long.MIN_VALUE);
    private final Clock clock;

    public RateLimiter() {
        this(Clock.systemUTC());
    }

    RateLimiter(Clock clock) {
        this.clock = clock;
    }

    /**
     * Counts one request for the key.
     *
     * @return 0 if it is allowed, otherwise the seconds to wait before retrying
     */
    public long tryAcquire(String key, int limit, Duration period) {
        long now = clock.millis();
        Window window = increment(key, period, now);

        if (window.count() <= limit) {
            return 0;
        }
        return secondsLeft(window, now);
    }

    /**
     * Checks the key without counting anything, for limits that only count some outcomes (e.g. failed logins).
     *
     * @return 0 if the live window has fewer than {@code limit} hits, otherwise the seconds until it ends
     */
    public long retryAfter(String key, int limit) {
        long now = clock.millis();
        Window window = windows.get(key);
        if (window == null || window.endsAt() <= now || window.count() < limit) {
            return 0;
        }
        return secondsLeft(window, now);
    }

    /** Counts one hit for the key, to be checked later with {@link #retryAfter}. */
    public void record(String key, Duration period) {
        increment(key, period, clock.millis());
    }

    private Window increment(String key, Duration period, long now) {
        cleanUpExpired(now);
        return windows.compute(key, (k, current) ->
                current == null || current.endsAt() <= now
                        ? new Window(now + period.toMillis(), 1)
                        : new Window(current.endsAt(), current.count() + 1));
    }

    private static long secondsLeft(Window window, long now) {
        return Math.max(1, (window.endsAt() - now + 999) / 1000);
    }

    /** Drops expired windows above the threshold, at most once per interval and by a single thread. */
    private void cleanUpExpired(long now) {
        if (windows.size() <= CLEANUP_THRESHOLD) {
            return;
        }
        long scheduled = nextCleanupAt.get();
        if (now < scheduled || !nextCleanupAt.compareAndSet(scheduled, now + CLEANUP_INTERVAL_MILLIS)) {
            return;
        }
        windows.values().removeIf(window -> window.endsAt() <= now);
    }

    int trackedKeys() {
        return windows.size();
    }

    private record Window(long endsAt, int count) { }
}
