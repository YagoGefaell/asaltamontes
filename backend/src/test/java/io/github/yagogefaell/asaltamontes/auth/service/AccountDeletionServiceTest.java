package io.github.yagogefaell.asaltamontes.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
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


import io.github.yagogefaell.asaltamontes.admin.repository.AdminAuditLogRepository;
import io.github.yagogefaell.asaltamontes.auth.dto.DeleteAccountRequest;
import io.github.yagogefaell.asaltamontes.auth.repository.RefreshSessionRepository;
import io.github.yagogefaell.asaltamontes.common.exceptions.ConflictException;
import io.github.yagogefaell.asaltamontes.common.exceptions.ForbiddenException;
import io.github.yagogefaell.asaltamontes.infrastructure.mail.MailSender;
import io.github.yagogefaell.asaltamontes.infrastructure.ratelimit.UserActionLimiter;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccountRole;
import io.github.yagogefaell.asaltamontes.user.repository.UserAccountRepository;

/** The confirmation of an account deletion for accounts that only have Google: delegated to the re-authentication (T24e). */
@ExtendWith(MockitoExtension.class)
class AccountDeletionServiceTest {

    @Mock private UserAccountRepository userRepository;
    @Mock private RefreshSessionRepository refreshSessions;
    @Mock private AccountTokenService tokens;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private UserActionLimiter limiter;
    @Mock private GoogleReauthService googleReauth;
    @Mock private MailSender mailSender;
    @Mock private AdminAuditLogRepository auditLog;
    @Mock private org.springframework.transaction.PlatformTransactionManager txManager;
    @Mock private org.springframework.context.ApplicationEventPublisher eventPublisher;

    private AccountDeletionService service;
    private UserAccount googleOnly;

    @BeforeEach
    void setUp() {
        service = new AccountDeletionService(userRepository, refreshSessions, tokens, passwordEncoder, limiter, googleReauth,
                mailSender, auditLog, new AccountDeletionProperties(), txManager, eventPublisher);
        googleOnly = new UserAccount();
        googleOnly.setId(7L);
        googleOnly.setEmail("ana@gmail.com");
        googleOnly.setRole(UserAccountRole.USER);
        googleOnly.setPasswordHash(null);
        when(userRepository.findById(7L)).thenReturn(Optional.of(googleOnly));
    }

    @Test
    void googleOnlyAccount_isDeactivatedOnlyWhenTheReauthenticationPasses() {
        when(userRepository.requestDeletion(anyLong(), any())).thenReturn(1);

        assertThat(service.request(googleOnly, new DeleteAccountRequest(null, "code")).scheduledFor()).isAfter(Instant.now());

        verify(googleReauth).verify(googleOnly, "code");
        verify(refreshSessions).revokeAllByUserId(anyLong(), any());
    }

    @Test
    void googleOnlyAccount_whenTheReauthenticationFails_nothingHappens() {
        doThrow(new ForbiddenException(AccountDeletionService.REAUTH_FAILED)).when(googleReauth).verify(any(), any());

        assertThatThrownBy(() -> service.request(googleOnly, new DeleteAccountRequest(null, "code")))
                .isInstanceOf(ForbiddenException.class).hasMessage(AccountDeletionService.REAUTH_FAILED);
        assertThatThrownBy(() -> service.request(googleOnly, null)).isInstanceOf(ForbiddenException.class);
        verify(userRepository, never()).requestDeletion(anyLong(), any());
        verify(refreshSessions, never()).revokeAllByUserId(anyLong(), any());
    }

    @Test
    void startingTheGoogleReauthentication_isOnlyForAccountsWithoutPassword() {
        UserAccount withPassword = new UserAccount();
        withPassword.setId(8L);
        withPassword.setPasswordHash("hash");
        when(userRepository.findById(8L)).thenReturn(Optional.of(withPassword));

        assertThatThrownBy(() -> service.startGoogleReauth(withPassword)).isInstanceOf(ConflictException.class);
        service.startGoogleReauth(googleOnly);
        verify(googleReauth).start(googleOnly);
        verify(googleReauth, never()).start(withPassword);
    }
}
