package io.github.yagogefaell.asaltamontes.infrastructure.security;

import java.util.function.Supplier;

import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;

import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import jakarta.servlet.http.HttpServletRequest;

/**
 * The "only the panel" rule of the hidden STAFF account (T45a, D-041), as the last rule of the authorization chain:
 * an authenticated account is allowed, except a STAFF one, which is allowed only what is in the allow-list below.
 * Allow-list, not block-list: a route added in the future is closed to STAFF by default. A denial reaches
 * {@link SecurityProblemHandler} (403, the common error format). Extends the authorization of {@code SecurityConfig}
 * without replacing anything (D-012); the login, refresh and logout live under {@code /auth/**}, which is public and
 * never reaches this rule.
 */
public class StaffAccessPolicy implements AuthorizationManager<RequestAuthorizationContext> {

    @Override
    public AuthorizationDecision check(Supplier<Authentication> authentication, RequestAuthorizationContext context) {
        Authentication current = authentication.get();
        if (current == null || !current.isAuthenticated() || current instanceof AnonymousAuthenticationToken) {
            return new AuthorizationDecision(false);
        }
        if (!(current.getPrincipal() instanceof UserAccount account) || !account.isStaff()) {
            return new AuthorizationDecision(true);
        }
        HttpServletRequest request = context.getRequest();
        String path = request.getRequestURI().substring(request.getContextPath().length());
        return new AuthorizationDecision(isAllowedForStaff(request.getMethod(), path));
    }

    /** What a STAFF account may call: its own identity and the administration API. */
    static boolean isAllowedForStaff(String method, String path) {
        if ("GET".equals(method) && "/api/users/me".equals(path)) {
            return true;
        }
        return "/api/admin".equals(path) || path.startsWith("/api/admin/");
    }
}
