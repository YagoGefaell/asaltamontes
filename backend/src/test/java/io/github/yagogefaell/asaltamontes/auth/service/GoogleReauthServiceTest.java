package io.github.yagogefaell.asaltamontes.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken;

import io.github.yagogefaell.asaltamontes.auth.domain.AccountTokenPurpose;
import io.github.yagogefaell.asaltamontes.auth.dto.GoogleReauthStartDto;
import io.github.yagogefaell.asaltamontes.common.exceptions.ConflictException;
import io.github.yagogefaell.asaltamontes.common.exceptions.ForbiddenException;
import io.github.yagogefaell.asaltamontes.common.exceptions.InvalidTokenException;
import io.github.yagogefaell.asaltamontes.infrastructure.google.GoogleAuthService;
import io.github.yagogefaell.asaltamontes.infrastructure.google.GoogleProperties;
import io.github.yagogefaell.asaltamontes.infrastructure.google.GoogleTokenVerifier;
import io.github.yagogefaell.asaltamontes.infrastructure.ratelimit.UserActionLimiter;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;

/** T24e: the Google re-authentication that confirms an account deletion (nonce, max_age, auth_time, same account). */
@ExtendWith(MockitoExtension.class)
class GoogleReauthServiceTest {

    private static final String REDIRECT = "https://app.example.org/settings/delete-account/google-return";

    @Mock private GoogleAuthService googleAuthService;
    @Mock private GoogleTokenVerifier googleTokenVerifier;
    @Mock private AccountTokenService tokens;
    @Mock private UserActionLimiter limiter;

    private GoogleProperties properties;
    private GoogleReauthService service;
    private UserAccount ana;

    @BeforeEach
    void setUp() {
        properties = new GoogleProperties();
        properties.setClientId("client-id");
        properties.setReauthRedirectUri(REDIRECT);
        service = new GoogleReauthService(properties, googleAuthService, googleTokenVerifier, tokens, limiter);
        ana = new UserAccount();
        ana.setId(7L);
        ana.setEmail("ana@gmail.com");
    }

    @Test
    void start_buildsTheUrlOnTheServer_withLoginPromptMaxAgeZeroNonceAndState() {
        when(tokens.issue(ana, AccountTokenPurpose.GOOGLE_REAUTH, Duration.ofMinutes(5))).thenReturn("the-nonce");

        GoogleReauthStartDto start = service.start(ana);

        URI url = URI.create(start.url());
        assertThat(url.getHost()).isEqualTo("accounts.google.com");
        assertThat(url.getRawQuery()).contains("client_id=client-id", "response_type=code", "prompt=login", "max_age=0",
                "nonce=the-nonce", "state=" + start.state(), "redirect_uri=https%3A%2F%2Fapp.example.org%2Fsettings%2Fdelete-account%2Fgoogle-return");
        assertThat(start.state()).hasSizeGreaterThanOrEqualTo(40);
        verify(limiter).googleReauthStart(7L);
    }

    @Test
    void start_isOffWhenTheRedirectUriIsNotConfigured() {
        properties.setReauthRedirectUri("");

        assertThatThrownBy(() -> service.start(ana)).isInstanceOf(ConflictException.class);
        verify(tokens, never()).issue(any(), any(), any());
    }

    @Test
    void verify_happyPath_consumesTheNonceOfThatUser() {
        stubGoogle(payload("ana@gmail.com", true, now(), now(), "the-nonce"));
        when(tokens.consume("the-nonce", AccountTokenPurpose.GOOGLE_REAUTH)).thenReturn(Optional.of(7L));

        service.verify(ana, "code");

        verify(tokens).consume("the-nonce", AccountTokenPurpose.GOOGLE_REAUTH);
    }

    @Test
    void verify_withoutAuthTime_isRefused_neverFallingBackToIat() {
        stubGoogle(payload("ana@gmail.com", true, now(), null, "the-nonce"));

        assertRefused();
        verify(tokens, never()).consume(any(), any());
    }

    @Test
    void verify_refusesStaleTokensOtherAccountsAndUnverifiedEmails() {
        long now = now();
        for (GoogleIdToken.Payload bad : new GoogleIdToken.Payload[] {
                payload("ana@gmail.com", true, now - 3600, now, "n"),     // issued long ago
                payload("ana@gmail.com", true, now, now - 3600, "n"),     // she typed her credentials long ago
                payload("ana@gmail.com", true, now, now + 3600, "n"),     // auth_time in the future
                payload("other@gmail.com", true, now, now, "n"),          // another Google account
                payload("ana@gmail.com", false, now, now, "n")}) {        // email not verified by Google
            stubGoogle(bad);
            assertRefused();
        }
        verify(tokens, never()).consume(any(), any());
    }

    @Test
    void verify_refusesAMissingReusedExpiredOrForeignNonce() {
        // no nonce in the token at all
        stubGoogle(payload("ana@gmail.com", true, now(), now(), null));
        when(tokens.consume(null, AccountTokenPurpose.GOOGLE_REAUTH)).thenReturn(Optional.empty());
        assertRefused();
        // unknown, used or expired: the token service finds nothing
        stubGoogle(payload("ana@gmail.com", true, now(), now(), "used"));
        when(tokens.consume("used", AccountTokenPurpose.GOOGLE_REAUTH)).thenReturn(Optional.empty());
        assertRefused();
        // a nonce that was issued to somebody else
        stubGoogle(payload("ana@gmail.com", true, now(), now(), "bea-nonce"));
        when(tokens.consume("bea-nonce", AccountTokenPurpose.GOOGLE_REAUTH)).thenReturn(Optional.of(99L));
        assertRefused();
    }

    @Test
    void verify_whenGoogleRejectsTheCodeOrThereIsNoCode_isTheSameRefusal() {
        when(googleAuthService.exchangeCodeForIdToken("code", REDIRECT)).thenThrow(new InvalidTokenException("boom"));
        assertRefused();
        assertThatThrownBy(() -> service.verify(ana, " ")).isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.verify(ana, null)).isInstanceOf(ForbiddenException.class);
    }

    private void assertRefused() {
        assertThatThrownBy(() -> service.verify(ana, "code"))
                .isInstanceOf(ForbiddenException.class).hasMessage(GoogleReauthService.REAUTH_FAILED);
    }

    private void stubGoogle(GoogleIdToken.Payload payload) {
        when(googleAuthService.exchangeCodeForIdToken("code", REDIRECT)).thenReturn("id-token");
        when(googleTokenVerifier.verify("id-token")).thenReturn(payload);
    }

    private static long now() {
        return Instant.now().getEpochSecond();
    }

    private static GoogleIdToken.Payload payload(String email, boolean verified, long issuedAt, Long authTime, String nonce) {
        GoogleIdToken.Payload payload = new GoogleIdToken.Payload();
        payload.setEmail(email);
        payload.setEmailVerified(verified);
        payload.setIssuedAtTimeSeconds(issuedAt);
        payload.setNonce(nonce);
        if (authTime != null) {
            payload.set("auth_time", authTime);
        }
        return payload;
    }
}
