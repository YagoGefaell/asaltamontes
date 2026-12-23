package io.github.yagogefaell.asaltamontes.auth.service;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken;

import io.github.yagogefaell.asaltamontes.auth.domain.AccountTokenPurpose;
import io.github.yagogefaell.asaltamontes.auth.dto.GoogleReauthStartDto;
import io.github.yagogefaell.asaltamontes.common.exceptions.ConflictException;
import io.github.yagogefaell.asaltamontes.common.exceptions.ForbiddenException;
import io.github.yagogefaell.asaltamontes.common.exceptions.InvalidTokenException;
import io.github.yagogefaell.asaltamontes.common.i18n.MessageKey;
import io.github.yagogefaell.asaltamontes.infrastructure.google.GoogleAuthService;
import io.github.yagogefaell.asaltamontes.infrastructure.google.GoogleProperties;
import io.github.yagogefaell.asaltamontes.infrastructure.google.GoogleTokenVerifier;
import io.github.yagogefaell.asaltamontes.infrastructure.ratelimit.UserActionLimiter;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import lombok.RequiredArgsConstructor;

/**
 * Re-authentication with Google for sensitive actions (T24e, BUG-87). The authorization URL is built here, not by the
 * browser library: it forces {@code prompt=login} and {@code max_age=0} and carries a one-use nonce that only this
 * backend issued for this user. Verifying a code then requires that nonce back in the signed id_token, an {@code auth_time}
 * that is present and recent, and the same verified email as the account. There is no fallback to {@code iat}: a token
 * without {@code auth_time} is refused. The normal Google login is not touched.
 */
@Service
@RequiredArgsConstructor
public class GoogleReauthService {

    static final String REAUTH_FAILED = "No hemos podido confirmar que seas tú";
    private static final Duration NONCE_TTL = Duration.ofMinutes(5);
    private static final long MAX_AGE_SECONDS = 300;
    private static final String AUTH_ENDPOINT = "https://accounts.google.com/o/oauth2/v2/auth";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final GoogleProperties properties;
    private final GoogleAuthService googleAuthService;
    private final GoogleTokenVerifier googleTokenVerifier;
    private final AccountTokenService tokens;
    private final UserActionLimiter limiter;

    /** The URL to send her to, and the anti-CSRF {@code state} the browser keeps and compares when she comes back. */
    @Transactional
    public GoogleReauthStartDto start(UserAccount user) {
        limiter.googleReauthStart(user.getId());
        String redirectUri = properties.getReauthRedirectUri();
        if (redirectUri == null || redirectUri.isBlank() || properties.getClientId() == null || properties.getClientId().isBlank()) {
            throw new ConflictException(MessageKey.of("auth.google.reauthUnavailable"));
        }
        String nonce = tokens.issue(user, AccountTokenPurpose.GOOGLE_REAUTH, NONCE_TTL);
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String state = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        String url = AUTH_ENDPOINT
                + "?client_id=" + enc(properties.getClientId())
                + "&redirect_uri=" + enc(redirectUri)
                + "&response_type=code"
                + "&scope=" + enc("openid email")
                + "&prompt=login"
                + "&max_age=0"
                + "&nonce=" + enc(nonce)
                + "&state=" + enc(state);
        return new GoogleReauthStartDto(url, state);
    }

    /**
     * Checks the code of a re-authentication started by {@link #start}; every failure is the same 403. Not transactional
     * on purpose (BUG-199): the code exchange and the certificates are HTTP calls to Google and must not hold a database
     * connection meanwhile (BUG-91). Only consuming the nonce runs in a transaction, its own.
     */
    public void verify(UserAccount user, String code) {
        String redirectUri = properties.getReauthRedirectUri();
        if (code == null || code.isBlank() || redirectUri == null || redirectUri.isBlank()) {
            throw new ForbiddenException(REAUTH_FAILED);
        }
        GoogleIdToken.Payload payload;
        try {
            payload = googleTokenVerifier.verify(googleAuthService.exchangeCodeForIdToken(code, redirectUri));
        } catch (InvalidTokenException e) {
            throw new ForbiddenException(REAUTH_FAILED);
        }
        if (!Boolean.TRUE.equals(payload.getEmailVerified()) || payload.getEmail() == null
                || !payload.getEmail().equalsIgnoreCase(user.getEmail()) || !isRecentLogin(payload)) {
            throw new ForbiddenException(REAUTH_FAILED);
        }
        // Last, so a refused token does not burn it; consuming is atomic, so a replay finds nothing
        String nonce = payload.getNonce();
        boolean ownNonce = tokens.consume(nonce, AccountTokenPurpose.GOOGLE_REAUTH).map(user.getId()::equals).orElse(false);
        if (!ownNonce) {
            throw new ForbiddenException(REAUTH_FAILED);
        }
    }

    /** She typed her Google credentials a moment ago. {@code auth_time} must be there: its absence is a refusal, never a pass. */
    private static boolean isRecentLogin(GoogleIdToken.Payload payload) {
        long now = Instant.now().getEpochSecond();
        Long issuedAt = payload.getIssuedAtTimeSeconds();
        Object authTime = payload.get("auth_time");
        if (issuedAt == null || now - issuedAt > MAX_AGE_SECONDS || !(authTime instanceof Number seconds)) {
            return false;
        }
        return now - seconds.longValue() <= MAX_AGE_SECONDS && seconds.longValue() <= now + 60;
    }

    private static String enc(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
