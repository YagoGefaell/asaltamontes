package io.github.yagogefaell.asaltamontes.auth.service;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import io.github.yagogefaell.asaltamontes.infrastructure.mail.MailProperties;
import io.github.yagogefaell.asaltamontes.infrastructure.mail.MailSender;
import io.github.yagogefaell.asaltamontes.infrastructure.ratelimit.UserActionLimiter;
import io.github.yagogefaell.asaltamontes.infrastructure.ratelimit.UserActionLimiter.EmailPermit;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import io.github.yagogefaell.asaltamontes.user.repository.UserAccountRepository;

/** BUG-084: when the source or whole-app email cap is hit, an email change answers like a normal one (no own error) and sends nothing. */
class EmailChangeServiceTest {

    @Test
    void sourceOrGlobalCap_answersAsIfItWentOut_andSendsNothing() {
        AccountTokenService tokens = mock(AccountTokenService.class);
        MailSender mailSender = mock(MailSender.class);
        UserAccountRepository users = mock(UserAccountRepository.class);
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        UserActionLimiter limiter = mock(UserActionLimiter.class);
        when(encoder.matches(anyString(), anyString())).thenReturn(true);
        when(limiter.mayEmail(anyString(), anyBoolean())).thenReturn(EmailPermit.SILENT_LIMIT);

        EmailChangeService service = new EmailChangeService(tokens, mailSender, mock(MailProperties.class),
                mock(VerificationProperties.class), users, encoder, limiter);
        UserAccount ana = new UserAccount();
        ana.setEmail("ana@test.local");
        ana.setPasswordHash("hash");

        assertThatCode(() -> service.request(ana, "nueva@test.local", "secret")).doesNotThrowAnyException();

        verify(tokens, never()).issue(any(), any(), any(), any());
        verify(mailSender, never()).send(any());
    }
}
