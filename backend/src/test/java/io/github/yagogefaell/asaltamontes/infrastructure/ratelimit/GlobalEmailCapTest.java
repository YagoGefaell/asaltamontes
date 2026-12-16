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

    @Test
    void gmailDotsAndGooglemail_countAsTheSameMailbox() {
        UserActionLimiter limiter = new UserActionLimiter(new RateLimiter(), new RateLimitProperties());

        assertThat(limiter.mayEmail("v.ictima@gmail.com", true)).isEqualTo(ALLOWED);
        assertThat(limiter.mayEmail("vi.ctima+x@gmail.com", true)).isEqualTo(ALLOWED);
        assertThat(limiter.mayEmail("V.I.C.T.I.M.A@googlemail.com", true)).isEqualTo(ALLOWED);
        assertThat(limiter.mayEmail("victima@gmail.com", true)).isEqualTo(EmailPermit.ADDRESS_LIMIT);
        // Dots are only meaningless at Gmail
        assertThat(UserActionLimiter.mailbox("a.b+x@test.local")).isEqualTo("a.b@test.local");
    }

    @Test
    void rotatingSlash64sInsideOneSlash48_sharesALooserCap() {
        RateLimitProperties props = new RateLimitProperties();
        props.setEmailsPerIpPerDay(1);
        props.setIpv6Slash48Factor(2);
        UserActionLimiter limiter = new UserActionLimiter(new RateLimiter(), props);
        MockHttpServletRequest request = new MockHttpServletRequest();
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        try {
            request.setRemoteAddr("2001:db8:aaaa:1::1");
            assertThat(limiter.mayEmail("a@test.local", true)).isEqualTo(ALLOWED);
            request.setRemoteAddr("2001:db8:aaaa:2::1");
            assertThat(limiter.mayEmail("b@test.local", true)).isEqualTo(ALLOWED);
            request.setRemoteAddr("2001:db8:aaaa:3::1");
            assertThat(limiter.mayEmail("c@test.local", true)).isEqualTo(EmailPermit.SILENT_LIMIT);
            // another /48 is not affected
            request.setRemoteAddr("2001:db8:bbbb:1::1");
            assertThat(limiter.mayEmail("d@test.local", true)).isEqualTo(ALLOWED);
        } finally {
            RequestContextHolder.resetRequestAttributes();
        }
    }
}
