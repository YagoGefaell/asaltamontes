package io.github.yagogefaell.asaltamontes.infrastructure.ratelimit;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import org.springframework.stereotype.Component;

import lombok.extern.slf4j.Slf4j;

/**
 * In-memory fixed-window counter per key. Enough for a single backend instance (D-007); with several
 * instances it would move to Redis.
 *
 * Keys follow {@code <action>:<kind>:<value>} (e.g. {@code login:user:ana}); the text before the second ':' is the key's
 * family ({@code login:user}). The value may come from the client, so the map is bounded (BUG-176): each family keeps at
 * most {@link #MAX_KEYS_PER_FAMILY} windows, so a flood of one family cannot push out the others, and the whole map at most
 * {@link #MAX_KEYS}. A new key over a cap is not counted (fails open: the other limits of the request still apply) until
 * expired windows are swept. Keys longer than {@link #MAX_KEY_LENGTH} are stored as a hash.
 */
@Slf4j
@Component
public class RateLimiter {

    static final int MAX_KEYS_PER_FAMILY = 10_000;
    static final int MAX_KEYS = 200_000;
    static final int MAX_KEY_LENGTH = 200;
    /** Families come from the code; above this, unexpected ones share a single bucket so the counters stay bounded too. */
    private static final int MAX_FAMILIES = 256;
    private static final String OTHER_FAMILY = "other";

    private static final int CLEANUP_THRESHOLD = 10_000;
    /** Minimum time between two sweeps, so live windows above the threshold do not cost O(n) per request. */
    private static final long CLEANUP_INTERVAL_MILLIS = Duration.ofSeconds(30).toMillis();

    private final Map<String, Window> windows = new ConcurrentHashMap<>();
    private final Map<String, AtomicInteger> familySizes = new ConcurrentHashMap<>();
    private final AtomicLong nextCleanupAt = new AtomicLong(Long.MIN_VALUE);
    private final AtomicLong nextFullWarningAt = new AtomicLong(Long.MIN_VALUE);
    /** A key was refused for a full cap: the next due sweep runs even below the threshold. */
    private volatile boolean refusedSinceSweep;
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

        if (window == null || window.count() <= limit) {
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
        Window window = windows.get(storedKey(key));
        if (window == null || window.endsAt() <= now || window.count() < limit) {
            return 0;
        }
        return secondsLeft(window, now);
    }

    /** Counts one hit for the key, to be checked later with {@link #retryAfter}. */
    public void record(String key, Duration period) {
        increment(key, period, clock.millis());
    }

    /** @return the updated window, or null if the key is new and a cap is full (not counted) */
    private Window increment(String key, Duration period, long now) {
        cleanUpExpired(now);
        return windows.compute(storedKey(key), (k, current) -> {
            if (current != null && current.endsAt() > now) {
                return new Window(current.endsAt(), current.count() + 1);
            }
            return current != null || reserve(k, now) ? new Window(now + period.toMillis(), 1) : null;
        });
    }

    private static long secondsLeft(Window window, long now) {
        return Math.max(1, (window.endsAt() - now + 999) / 1000);
    }

    /** Takes a slot for a new key in its family and in the map; false if a cap is full. */
    private boolean reserve(String key, long now) {
        String family = familyOf(key);
        if (windows.size() >= MAX_KEYS) {
            refused("all", now);
            return false;
        }
        AtomicInteger size = familySize(family);
        if (size.incrementAndGet() > MAX_KEYS_PER_FAMILY) {
            size.decrementAndGet();
            refused(family, now);
            return false;
        }
        return true;
    }

    private AtomicInteger familySize(String family) {
        AtomicInteger size = familySizes.get(family);
        if (size != null) {
            return size;
        }
        return familySizes.computeIfAbsent(familySizes.size() < MAX_FAMILIES ? family : OTHER_FAMILY,
                f -> new AtomicInteger());
    }

    private void refused(String family, long now) {
        refusedSinceSweep = true;
        long scheduled = nextFullWarningAt.get();
        if (now >= scheduled && nextFullWarningAt.compareAndSet(scheduled, now + CLEANUP_INTERVAL_MILLIS)) {
            log.warn("Rate limiter full for '{}': new keys are not counted until expired windows are swept", family);
        }
    }

    /** Drops expired windows above the threshold, at most once per interval and by a single thread. */
    private void cleanUpExpired(long now) {
        if (windows.size() <= CLEANUP_THRESHOLD && !refusedSinceSweep) {
            return;
        }
        long scheduled = nextCleanupAt.get();
        if (now < scheduled || !nextCleanupAt.compareAndSet(scheduled, now + CLEANUP_INTERVAL_MILLIS)) {
            return;
        }
        refusedSinceSweep = false;
        windows.forEach((key, window) -> {
            if (window.endsAt() <= now && windows.remove(key, window)) {
                AtomicInteger size = familySizes.get(familyOf(key));
                (size != null ? size : familySizes.get(OTHER_FAMILY)).decrementAndGet();
            }
        });
    }

    /** Text before the second ':' (or the first one if there is only one): {@code login:user:ana} → {@code login:user}. */
    static String familyOf(String key) {
        int first = key.indexOf(':');
        if (first < 0) {
            return key;
        }
        int second = key.indexOf(':', first + 1);
        return key.substring(0, second < 0 ? first : second);
    }

    /** The key itself, or its family plus a SHA-256 of it when it is too long to keep in memory as is. */
    static String storedKey(String key) {
        if (key.length() <= MAX_KEY_LENGTH) {
            return key;
        }
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(key.getBytes(StandardCharsets.UTF_8));
            String family = familyOf(key);
            return family.substring(0, Math.min(family.length(), 64)) + ":#"
                    + Base64.getUrlEncoder().withoutPadding().encodeToString(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is always available", e);
        }
    }

    int trackedKeys() {
        return windows.size();
    }

    int longestTrackedKey() {
        return windows.keySet().stream().mapToInt(String::length).max().orElse(0);
    }

    private record Window(long endsAt, int count) { }
}
