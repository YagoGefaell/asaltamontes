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
        for (int i = 0; i < 10_001; i++) {
            limiter.tryAcquire("live-" + i, 1, Duration.ofHours(1));
        }
        // The map is over the threshold but every window is live: the first sweep removes nothing.
        limiter.tryAcquire("trigger", 1, Duration.ofHours(1));
        assertThat(limiter.trackedKeys()).isEqualTo(10_003);

        // "short" has expired, but the next sweep is not due yet: no O(n) scan on each request.
        now = now.plusSeconds(5);
        limiter.tryAcquire("live-0", 1, Duration.ofHours(1));
        assertThat(limiter.trackedKeys()).isEqualTo(10_003);

        now = now.plusSeconds(26);
        limiter.tryAcquire("live-0", 1, Duration.ofHours(1));
        assertThat(limiter.trackedKeys()).isEqualTo(10_002);
    }

    @Test
    void limitsStillApplyAboveTheThreshold() {
        RateLimiter limiter = new RateLimiter(clock);
        for (int i = 0; i < 10_001; i++) {
            limiter.tryAcquire("live-" + i, 1, Duration.ofHours(1));
        }

        assertThat(limiter.tryAcquire("live-0", 1, Duration.ofHours(1))).isEqualTo(3600);
        assertThat(limiter.tryAcquire("fresh", 1, Duration.ofHours(1))).isZero();
    }
}
