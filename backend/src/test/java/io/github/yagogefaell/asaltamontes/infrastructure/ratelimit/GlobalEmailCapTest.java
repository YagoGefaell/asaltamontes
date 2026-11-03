package io.github.yagogefaell.asaltamontes.infrastructure.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** BUG-084: whole-app daily cap of account emails, on top of the per-address one. */
class GlobalEmailCapTest {

    @Test
    void stopsSendingOnceTheGlobalDailyCapIsReached_whoeverTheAddressIs() {
        RateLimitProperties props = new RateLimitProperties();
        props.setEmailsGlobalPerDay(3);
        UserActionLimiter limiter = new UserActionLimiter(new RateLimiter(), props);

        assertThat(limiter.mayEmail("a@test.local")).isTrue();
        assertThat(limiter.mayEmail("b@test.local")).isTrue();
        assertThat(limiter.mayEmail("c@test.local")).isTrue();
        assertThat(limiter.mayEmail("d@test.local")).isFalse();
    }

    @Test
    void emailsRefusedByTheAddressCapDoNotSpendTheGlobalOne() {
        RateLimitProperties props = new RateLimitProperties();
        props.setEmailsPerAddressPerHour(1);
        props.setEmailsGlobalPerDay(2);
        UserActionLimiter limiter = new UserActionLimiter(new RateLimiter(), props);

        assertThat(limiter.mayEmail("a@test.local")).isTrue();
        assertThat(limiter.mayEmail("a@test.local")).isFalse();
        assertThat(limiter.mayEmail("a@test.local")).isFalse();
        assertThat(limiter.mayEmail("b@test.local")).isTrue();
    }

    @Test
    void doesNothingWhenRateLimitingIsOff() {
        RateLimitProperties props = new RateLimitProperties();
        props.setEnabled(false);
        props.setEmailsGlobalPerDay(0);
        assertThat(new UserActionLimiter(new RateLimiter(), props).mayEmail("a@test.local")).isTrue();
    }
}
