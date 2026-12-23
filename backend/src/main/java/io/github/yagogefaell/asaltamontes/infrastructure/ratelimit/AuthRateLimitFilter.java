package io.github.yagogefaell.asaltamontes.infrastructure.ratelimit;

import java.io.ByteArrayInputStream;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Locale;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.UrlPathHelper;

import com.fasterxml.jackson.databind.ObjectMapper;

import io.github.yagogefaell.asaltamontes.auth.dto.LoginRequest;
import io.github.yagogefaell.asaltamontes.common.i18n.ServerMessages;
import io.github.yagogefaell.asaltamontes.infrastructure.security.ProblemDetailWriter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Brute-force protection for the authentication endpoints (T06b): every login attempt per IP, failed logins per
 * username (BUG-175), register and refresh per IP. IPv6 is keyed on the /64 plus a looser bucket on the /48 (BUG-178). Answers 429 ProblemDetail with Retry-After.
 *
 * The client IP is request.getRemoteAddr(): in the prod profile Tomcat's RemoteIpValve resolves it from X-Forwarded-For
 * (server.forward-headers-strategy=native, only when the peer is a private-network proxy), which is only trustworthy once the backend is reachable
 * exclusively through the nginx proxy (T07).
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class AuthRateLimitFilter extends OncePerRequestFilter {

    private static final Duration PERIOD = Duration.ofMinutes(1);
    private static final int MAX_LOGIN_BODY_BYTES = 4096;
    /** Defaults: URL-decodes and strips ;params. Thread-safe once configured. */
    private static final UrlPathHelper PATHS = new UrlPathHelper();

    private final RateLimiter rateLimiter;
    private final RateLimitProperties properties;
    private final ProblemDetailWriter problemDetailWriter;
    private final ObjectMapper objectMapper;

    public AuthRateLimitFilter(RateLimiter rateLimiter, RateLimitProperties properties,
                               ProblemDetailWriter problemDetailWriter, ObjectMapper objectMapper) {
        this.rateLimiter = rateLimiter;
        this.properties = properties;
        this.problemDetailWriter = problemDetailWriter;
        this.objectMapper = objectMapper;
    }

    @Override
    protected boolean shouldNotFilter(@NonNull HttpServletRequest request) {
        return !properties.isEnabled() || !"POST".equals(request.getMethod())
                || !pathOf(request).startsWith("/auth/");
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response,
                                    @NonNull FilterChain filterChain) throws ServletException, IOException {
        String remoteAddr = request.getRemoteAddr();
        String ip = ClientIp.key(remoteAddr);
        String net = ClientIp.wideKey(remoteAddr);
        HttpServletRequest forwarded = request;
        long retryAfter;
        String loginFailuresKey = null;

        switch (pathOf(request)) {
            case "/auth/login" -> {
                CachedBodyRequest cached = new CachedBodyRequest(request);
                forwarded = cached;
                retryAfter = perIp("login", ip, net, properties.getLoginPerMinute());
                String username = usernameOf(cached.body);
                if (username != null) {
                    // BUG-175: the username comes from whoever calls, so only failures count against it (see below)
                    loginFailuresKey = "login:user:" + username;
                    if (retryAfter == 0) {
                        retryAfter = rateLimiter.retryAfter(loginFailuresKey, properties.getLoginFailuresPerUsernamePerMinute());
                    }
                }
            }
            case "/auth/register" -> retryAfter = perIp("register", ip, net, properties.getRegisterPerMinute());
            case "/auth/google" -> retryAfter = perIp("google", ip, net, properties.getGooglePerMinute());
            case "/auth/google/complete" -> retryAfter = perIp("google-complete", ip, net, properties.getRegisterPerMinute());
            case "/auth/verify-email" -> retryAfter = perIp("verify-email", ip, net, properties.getVerifyEmailPerMinute());
            case "/auth/forgot-password" -> retryAfter = perIp("forgot-password", ip, net, properties.getPasswordResetPerMinute());
            case "/auth/reset-password" -> retryAfter = perIp("reset-password", ip, net, properties.getPasswordResetPerMinute());
            case "/auth/confirm-email-change" -> retryAfter = perIp("confirm-email", ip, net, properties.getVerifyEmailPerMinute());
            case "/auth/refresh" -> retryAfter = perIp("refresh", ip, net, properties.getRefreshPerMinute());
            default -> retryAfter = 0;
        }

        if (retryAfter > 0) {
            response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(retryAfter));
            problemDetailWriter.write(response, request, HttpStatus.TOO_MANY_REQUESTS, "Too Many Requests",
                    ServerMessages.get(request, "auth.rateLimit", String.valueOf(retryAfter)));
            return;
        }

        filterChain.doFilter(forwarded, response);

        if (loginFailuresKey != null && response.getStatus() == HttpStatus.UNAUTHORIZED.value()) {
            rateLimiter.record(loginFailuresKey, PERIOD);
        }
    }

    /**
     * The per-IP limit (IPv6: per /64) and, for IPv6, a looser one on the /48 (BUG-178). The /48 is only spent by
     * requests the /64 lets through, so one noisy /64 does not use up the share of its neighbours by itself.
     */
    private long perIp(String action, String ip, String net, int limit) {
        long retryAfter = rateLimiter.tryAcquire(action + ":ip:" + ip, limit, PERIOD);
        if (retryAfter == 0 && net != null) {
            retryAfter = rateLimiter.tryAcquire(action + ":net:" + net, limit * properties.getIpv6Slash48Factor(), PERIOD);
        }
        return retryAfter;
    }

    /**
     * The path as MVC sees it, not the raw URI (BUG-174): percent-decoded, without ;params and with repeated slashes
     * collapsed, so /auth/%6cogin or /auth/login;x=y count as /auth/login. The trailing slash and the case are dropped
     * too: matching more variants than MVC routes only makes the limit stricter.
     */
    private static String pathOf(HttpServletRequest request) {
        String path;
        try {
            path = PATHS.getPathWithinApplication(request);
        } catch (IllegalArgumentException e) {
            path = request.getRequestURI().substring(request.getContextPath().length()); // Malformed %-escape: MVC rejects it
        }
        if (path.length() > 1 && path.endsWith("/")) {
            path = path.substring(0, path.length() - 1);
        }
        return path.toLowerCase(Locale.ROOT);
    }

    /**
     * The username exactly as the controller will read it (BUG-177): same ObjectMapper and same DTO, so the coercions
     * Jackson applies there (a JSON number or boolean becomes its text) apply here too.
     */
    private String usernameOf(byte[] body) {
        if (body.length == 0 || body.length > MAX_LOGIN_BODY_BYTES) {
            return null;
        }
        try {
            String username = objectMapper.readValue(body, LoginRequest.class).username();
            return username != null ? username.toLowerCase(Locale.ROOT) : null;
        } catch (IOException e) {
            return null; // Not a LoginRequest: the controller cannot read it either and answers 400
        }
    }

    /** Reads the body once so the filter can inspect it and the controller can still read it. */
    private static final class CachedBodyRequest extends HttpServletRequestWrapper {

        private final byte[] body;

        CachedBodyRequest(HttpServletRequest request) throws IOException {
            super(request);
            this.body = request.getInputStream().readNBytes(MAX_LOGIN_BODY_BYTES + 1);
        }

        @Override
        public ServletInputStream getInputStream() {
            ByteArrayInputStream input = new ByteArrayInputStream(body);
            return new ServletInputStream() {
                @Override
                public int read() {
                    return input.read();
                }

                @Override
                public int read(@NonNull byte[] buffer, int offset, int length) {
                    return input.read(buffer, offset, length);
                }

                @Override
                public boolean isFinished() {
                    return input.available() == 0;
                }

                @Override
                public boolean isReady() {
                    return true;
                }

                @Override
                public void setReadListener(ReadListener listener) {
                    throw new UnsupportedOperationException();
                }
            };
        }

        @Override
        public BufferedReader getReader() {
            return new BufferedReader(new InputStreamReader(getInputStream(), StandardCharsets.UTF_8));
        }
    }
}
