package io.github.yagogefaell.asaltamontes.infrastructure.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;

class RateLimiterTest {

    private Instant now = Instant.parse("2026-10-21T10:00:00Z");
    private final Clock clock = new Clock() {
        @Override public ZoneOffset getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(java.time.ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
    };

    @Test
    void allowsUpToTheLimitThenAsksToWaitUntilTheWindowEnds() {
        RateLimiter limiter = new RateLimiter(clock);

        for (int i = 0; i < 3; i++) {
            assertThat(limiter.tryAcquire("key", 3, Duration.ofMinutes(1))).isZero();
        }
        now = now.plusSeconds(20);
        assertThat(limiter.tryAcquire("key", 3, Duration.ofMinutes(1))).isEqualTo(40);
    }

    @Test
    void retryAfterOnlyLooksAndRecordCounts() {
        RateLimiter limiter = new RateLimiter(clock);

        assertThat(limiter.retryAfter("key", 2)).isZero();
        assertThat(limiter.retryAfter("key", 2)).isZero();
        assertThat(limiter.trackedKeys()).isZero();

        limiter.record("key", Duration.ofMinutes(1));
        assertThat(limiter.retryAfter("key", 2)).isZero();
        limiter.record("key", Duration.ofMinutes(1));
        now = now.plusSeconds(15);
        assertThat(limiter.retryAfter("key", 2)).isEqualTo(45);

        now = now.plusSeconds(45);
        assertThat(limiter.retryAfter("key", 2)).isZero();
    }

    @Test
    void startsAgainInTheNextWindow() {
        RateLimiter limiter = new RateLimiter(clock);
        limiter.tryAcquire("key", 1, Duration.ofMinutes(1));

        now = now.plusSeconds(61);

        assertThat(limiter.tryAcquire("key", 1, Duration.ofMinutes(1))).isZero();
    }

    @Test
    void keysAreIndependent() {
        RateLimiter limiter = new RateLimiter(clock);
        limiter.tryAcquire("a", 1, Duration.ofMinutes(1));

        assertThat(limiter.tryAcquire("b", 1, Duration.ofMinutes(1))).isZero();
        assertThat(limiter.tryAcquire("a", 1, Duration.ofMinutes(1))).isPositive();
    }

    @Test
    void sweepsExpiredWindowsAtMostOncePerIntervalAboveTheThreshold() {
        RateLimiter limiter = new RateLimiter(clock);
        limiter.tryAcquire("short", 1, Duration.ofSeconds(1));
        fillLive(limiter, 10_001);
        // The map is over the threshold but every window is live: the first sweep removes nothing.
        limiter.tryAcquire("trigger", 1, Duration.ofHours(1));
        assertThat(limiter.trackedKeys()).isEqualTo(10_003);

        // "short" has expired, but the next sweep is not due yet: no O(n) scan on each request.
        now = now.plusSeconds(5);
        limiter.tryAcquire(liveKey(0), 1, Duration.ofHours(1));
        assertThat(limiter.trackedKeys()).isEqualTo(10_003);

        now = now.plusSeconds(26);
        limiter.tryAcquire(liveKey(0), 1, Duration.ofHours(1));
        assertThat(limiter.trackedKeys()).isEqualTo(10_002);
    }

    @Test
    void limitsStillApplyAboveTheThreshold() {
        RateLimiter limiter = new RateLimiter(clock);
        fillLive(limiter, 10_001);

        assertThat(limiter.tryAcquire(liveKey(0), 1, Duration.ofHours(1))).isEqualTo(3600);
        assertThat(limiter.tryAcquire("fresh", 1, Duration.ofHours(1))).isZero();
    }

    @Test
    void keysOfOneFamilyStopGrowingAtTheCap() {
        RateLimiter limiter = new RateLimiter(clock);

        for (int i = 0; i < 3 * RateLimiter.MAX_KEYS_PER_FAMILY; i++) {
            limiter.tryAcquire("password-reset:key:user" + i + "@example.com", 3, Duration.ofDays(1));
        }

        assertThat(limiter.trackedKeys()).isEqualTo(RateLimiter.MAX_KEYS_PER_FAMILY);
    }

    @Test
    void aFullFamilyKeepsItsCountersAndDoesNotBlockTheOthers() {
        RateLimiter limiter = new RateLimiter(clock);
        for (int i = 0; i < RateLimiter.MAX_KEYS_PER_FAMILY; i++) {
            limiter.tryAcquire("login:user:u" + i, 1, Duration.ofMinutes(1));
        }

        // Existing windows keep counting; a new key of the full family is let through without being tracked
        assertThat(limiter.tryAcquire("login:user:u0", 1, Duration.ofMinutes(1))).isPositive();
        assertThat(limiter.tryAcquire("login:user:new", 1, Duration.ofMinutes(1))).isZero();
        assertThat(limiter.tryAcquire("login:user:new", 1, Duration.ofMinutes(1))).isZero();
        // Another family is unaffected
        assertThat(limiter.tryAcquire("login:ip:10.0.0.1", 1, Duration.ofMinutes(1))).isZero();
        assertThat(limiter.tryAcquire("login:ip:10.0.0.1", 1, Duration.ofMinutes(1))).isPositive();
    }

    @Test
    void aFullFamilyGetsRoomBackWhenItsWindowsExpire() {
        RateLimiter limiter = new RateLimiter(clock);
        for (int i = 0; i < RateLimiter.MAX_KEYS_PER_FAMILY; i++) {
            limiter.tryAcquire("login:user:u" + i, 1, Duration.ofMinutes(1));
        }
        limiter.tryAcquire("login:user:new", 1, Duration.ofMinutes(1)); // refused: asks for a sweep

        now = now.plusSeconds(61);
        limiter.tryAcquire("login:user:new", 1, Duration.ofMinutes(1));

        assertThat(limiter.trackedKeys()).isEqualTo(1);
        assertThat(limiter.tryAcquire("login:user:new", 1, Duration.ofMinutes(1))).isPositive();
    }

    @Test
    void longKeysAreStoredAsAHashAndStillLimited() {
        RateLimiter limiter = new RateLimiter(clock);
        String prefix = "login:user:" + "a".repeat(4000);

        assertThat(limiter.tryAcquire(prefix + "1", 1, Duration.ofMinutes(1))).isZero();
        assertThat(limiter.tryAcquire(prefix + "1", 1, Duration.ofMinutes(1))).isPositive();
        // Same long prefix, different key: not merged with the first one
        assertThat(limiter.tryAcquire(prefix + "2", 1, Duration.ofMinutes(1))).isZero();

        assertThat(limiter.longestTrackedKey()).isLessThanOrEqualTo(RateLimiter.MAX_KEY_LENGTH);
        assertThat(RateLimiter.familyOf(RateLimiter.storedKey(prefix + "1"))).isEqualTo("login:user");
    }

    @Test
    void theFamilyIsTheTextBeforeTheSecondColon() {
        assertThat(RateLimiter.familyOf("login:ip:2001:db8::/64")).isEqualTo("login:ip");
        assertThat(RateLimiter.familyOf("mail-to:h:ana@example.com")).isEqualTo("mail-to:h");
        assertThat(RateLimiter.familyOf("mail-global:d")).isEqualTo("mail-global");
        assertThat(RateLimiter.familyOf("solo")).isEqualTo("solo");
    }

    /** Spreads live windows over several families so no family cap is reached. */
    private static void fillLive(RateLimiter limiter, int count) {
        for (int i = 0; i < count; i++) {
            limiter.tryAcquire(liveKey(i), 1, Duration.ofHours(1));
        }
    }

    private static String liveKey(int i) {
        return "live" + (i % 4) + ":key:" + i;
    }
}
