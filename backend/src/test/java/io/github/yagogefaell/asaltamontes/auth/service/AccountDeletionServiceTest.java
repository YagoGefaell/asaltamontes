package io.github.yagogefaell.asaltamontes.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken;

import io.github.yagogefaell.asaltamontes.admin.repository.AdminAuditLogRepository;
import io.github.yagogefaell.asaltamontes.auth.dto.DeleteAccountRequest;
import io.github.yagogefaell.asaltamontes.auth.repository.RefreshSessionRepository;
import io.github.yagogefaell.asaltamontes.common.exceptions.ForbiddenException;
import io.github.yagogefaell.asaltamontes.common.exceptions.InvalidTokenException;
import io.github.yagogefaell.asaltamontes.infrastructure.google.GoogleAuthService;
import io.github.yagogefaell.asaltamontes.infrastructure.google.GoogleTokenVerifier;
import io.github.yagogefaell.asaltamontes.infrastructure.mail.MailSender;
import io.github.yagogefaell.asaltamontes.infrastructure.ratelimit.UserActionLimiter;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccountRole;
import io.github.yagogefaell.asaltamontes.user.repository.UserAccountRepository;

/** The confirmation of an account deletion for accounts that only have Google: a fresh code of the same Google account. */
@ExtendWith(MockitoExtension.class)
class AccountDeletionServiceTest {

    @Mock private UserAccountRepository userRepository;
    @Mock private RefreshSessionRepository refreshSessions;
    @Mock private AccountTokenService tokens;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private UserActionLimiter limiter;
    @Mock private GoogleAuthService googleAuthService;
    @Mock private GoogleTokenVerifier googleTokenVerifier;
    @Mock private MailSender mailSender;
    @Mock private AdminAuditLogRepository auditLog;

    private AccountDeletionService service;
    private UserAccount googleOnly;

    @BeforeEach
    void setUp() {
        service = new AccountDeletionService(userRepository, refreshSessions, tokens, passwordEncoder, limiter, googleAuthService,
                googleTokenVerifier, mailSender, auditLog, new AccountDeletionProperties());
        googleOnly = new UserAccount();
        googleOnly.setId(7L);
        googleOnly.setEmail("ana@gmail.com");
        googleOnly.setRole(UserAccountRole.USER);
        googleOnly.setPasswordHash(null);
        when(userRepository.findById(7L)).thenReturn(Optional.of(googleOnly));
    }

    @Test
    void googleOnlyAccount_withAFreshCodeOfItsOwnGoogleAccount_isDeactivated() {
        long now = Instant.now().getEpochSecond();
        stubGoogle(payload("ana@gmail.com", true, now, now));
        when(userRepository.requestDeletion(anyLong(), any())).thenReturn(1);

        assertThat(service.request(googleOnly, new DeleteAccountRequest(null, "code")).scheduledFor()).isAfter(Instant.now());

        verify(refreshSessions).revokeAllByUserId(anyLong(), any());
    }

    @Test
    void googleOnlyAccount_withoutCode_isRefused() {
        assertThatThrownBy(() -> service.request(googleOnly, new DeleteAccountRequest("some-password", null)))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.request(googleOnly, new DeleteAccountRequest(null, " ")))
                .isInstanceOf(ForbiddenException.class);
        verify(userRepository, never()).requestDeletion(anyLong(), any());
    }

    @Test
    void googleOnlyAccount_rejectsStaleOtherAccountAndUnverifiedTokens() {
        long now = Instant.now().getEpochSecond();
        for (GoogleIdToken.Payload bad : new GoogleIdToken.Payload[] {
                payload("ana@gmail.com", true, now - 3600, null),            // issued long ago
                payload("ana@gmail.com", true, now, now - 3600),             // she typed her credentials long ago
                payload("ana@gmail.com", true, now, null),                   // no auth_time: not provably recent
                payload("ana@gmail.com", true, now, now + 3600),             // auth_time in the future
                payload("ana@gmail.com", true, now + 3600, now),             // iat in the future
                payload("other@gmail.com", true, now, now),                 // another Google account
                payload("ana@gmail.com", false, now, now)}) {               // email not verified by Google
            stubGoogle(bad);
            assertThatThrownBy(() -> service.request(googleOnly, new DeleteAccountRequest(null, "code")))
                    .isInstanceOf(ForbiddenException.class).hasMessage(AccountDeletionService.REAUTH_FAILED);
        }
        verify(userRepository, never()).requestDeletion(anyLong(), any());
    }

    @Test
    void googleOnlyAccount_whenGoogleRejectsTheCode_getsTheSameAnswer() {
        when(googleAuthService.exchangeCodeForIdToken("code")).thenThrow(new InvalidTokenException("boom"));

        assertThatThrownBy(() -> service.request(googleOnly, new DeleteAccountRequest(null, "code")))
                .isInstanceOf(ForbiddenException.class).hasMessage(AccountDeletionService.REAUTH_FAILED);
    }

    private void stubGoogle(GoogleIdToken.Payload payload) {
        when(googleAuthService.exchangeCodeForIdToken("code")).thenReturn("id-token");
        when(googleTokenVerifier.verify("id-token")).thenReturn(payload);
    }

    private static GoogleIdToken.Payload payload(String email, boolean verified, long issuedAt, Long authTime) {
        GoogleIdToken.Payload payload = new GoogleIdToken.Payload();
        payload.setEmail(email);
        payload.setEmailVerified(verified);
        payload.setIssuedAtTimeSeconds(issuedAt);
        if (authTime != null) {
            payload.set("auth_time", authTime);
        }
        return payload;
    }
}
