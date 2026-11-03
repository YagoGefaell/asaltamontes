package io.github.yagogefaell.asaltamontes.infrastructure.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import io.github.yagogefaell.asaltamontes.infrastructure.ratelimit.UserActionLimiter.EmailPermit;

/** BUG-084: whole-app daily cap of account emails, on top of the per-address one. */
class GlobalEmailCapTest {

    private static final EmailPermit ALLOWED = EmailPermit.ALLOWED;

    @Test
    void stopsSendingOnceTheGlobalDailyCapIsReached_whoeverTheAddressIs() {
        RateLimitProperties props = new RateLimitProperties();
        props.setEmailsGlobalPerDay(3);
        UserActionLimiter limiter = new UserActionLimiter(new RateLimiter(), props);

        assertThat(limiter.mayEmail("a@test.local", false)).isEqualTo(ALLOWED);
        assertThat(limiter.mayEmail("b@test.local", false)).isEqualTo(ALLOWED);
        assertThat(limiter.mayEmail("c@test.local", false)).isEqualTo(ALLOWED);
        assertThat(limiter.mayEmail("d@test.local", false)).isNotEqualTo(ALLOWED);
    }

    @Test
    void emailsRefusedByTheAddressCapDoNotSpendTheGlobalOne() {
        RateLimitProperties props = new RateLimitProperties();
        props.setEmailsPerAddressPerHour(1);
        props.setEmailsGlobalPerDay(2);
        UserActionLimiter limiter = new UserActionLimiter(new RateLimiter(), props);

        assertThat(limiter.mayEmail("a@test.local", false)).isEqualTo(ALLOWED);
        assertThat(limiter.mayEmail("a@test.local", false)).isNotEqualTo(ALLOWED);
        assertThat(limiter.mayEmail("a@test.local", false)).isNotEqualTo(ALLOWED);
        assertThat(limiter.mayEmail("b@test.local", false)).isEqualTo(ALLOWED);
    }

    @Test
    void doesNothingWhenRateLimitingIsOff() {
        RateLimitProperties props = new RateLimitProperties();
        props.setEnabled(false);
        props.setEmailsGlobalPerDay(0);
        assertThat(new UserActionLimiter(new RateLimiter(), props).mayEmail("a@test.local", true)).isEqualTo(ALLOWED);
    }

    @Test
    void anonymousRequestsCannotUseTheShareReservedForLoggedInUsers() {
        RateLimitProperties props = new RateLimitProperties();
        props.setEmailsGlobalPerDay(3);
        props.setEmailsGlobalReservedForUsersPerDay(1);
        UserActionLimiter limiter = new UserActionLimiter(new RateLimiter(), props);

        assertThat(limiter.mayEmail("a@test.local", true)).isEqualTo(ALLOWED);
        assertThat(limiter.mayEmail("b@test.local", true)).isEqualTo(ALLOWED);
        assertThat(limiter.mayEmail("c@test.local", true)).isEqualTo(EmailPermit.SILENT_LIMIT);
        // the reserved part is still there for a resend or an email change
        assertThat(limiter.mayEmail("d@test.local", false)).isEqualTo(ALLOWED);
        assertThat(limiter.mayEmail("e@test.local", false)).isEqualTo(EmailPermit.SILENT_LIMIT);
    }

    @Test
    void oneIpCannotSpendMoreThanItsDailyShare_andIsSilent() {
        RateLimitProperties props = new RateLimitProperties();
        props.setEmailsPerIpPerDay(2);
        UserActionLimiter limiter = new UserActionLimiter(new RateLimiter(), props);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("2001:db8:1:2:aaaa::1");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        try {
            assertThat(limiter.mayEmail("a@test.local", true)).isEqualTo(ALLOWED);
            assertThat(limiter.mayEmail("b@test.local", true)).isEqualTo(ALLOWED);
            assertThat(limiter.mayEmail("c@test.local", true)).isEqualTo(EmailPermit.SILENT_LIMIT);
            // another address of the same /64 shares the counter...
            request.setRemoteAddr("2001:db8:1:2:bbbb::9");
            assertThat(limiter.mayEmail("d@test.local", true)).isEqualTo(EmailPermit.SILENT_LIMIT);
            // ...and a different /64 does not
            request.setRemoteAddr("2001:db8:1:3::1");
            assertThat(limiter.mayEmail("e@test.local", true)).isEqualTo(ALLOWED);
        } finally {
            RequestContextHolder.resetRequestAttributes();
        }
    }
}
