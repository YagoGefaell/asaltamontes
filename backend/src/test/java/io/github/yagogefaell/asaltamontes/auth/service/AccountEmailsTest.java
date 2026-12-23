package io.github.yagogefaell.asaltamontes.auth.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Locale;

import org.junit.jupiter.api.Test;

import io.github.yagogefaell.asaltamontes.infrastructure.mail.OutgoingEmail;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import io.github.yagogefaell.asaltamontes.user.domain.UserProfile;

/** T131c: the account emails go in the language she saved, Spanish if she never chose one. */
class AccountEmailsTest {

    private static final Locale ES = Locale.forLanguageTag("es");
    private static final Locale EN = Locale.forLanguageTag("en");

    @Test
    void inSpanish_theVerificationEmailIsAsBefore() {
        OutgoingEmail email = AccountEmails.verifyEmail("ana@test.local", "https://app/verify?token=abc", 24, ES);

        assertThat(email.subject()).isEqualTo("Confirma tu email en Asaltamontes Female");
        assertThat(email.textBody()).isEqualTo("Hola,\n\nGracias por unirte a Asaltamontes Female. Confirma tu email abriendo este enlace:\n\n"
                + "https://app/verify?token=abc\n\nEl enlace caduca en 24 horas. Si no has creado una cuenta, ignora este mensaje.\n");
        assertThat(email.htmlBody()).contains("<h2>Confirma tu email</h2>", ">Verificar mi email</a>",
                "El enlace caduca en 24 horas.");
    }

    @Test
    void inEnglish_everyPartIsInEnglish_andTheLinkIsKept() {
        OutgoingEmail email = AccountEmails.resetPassword("ana@test.local", "https://app/reset?token=abc", 30, EN);

        assertThat(email.subject()).isEqualTo("Reset your Asaltamontes Female password");
        assertThat(email.textBody()).contains("https://app/reset?token=abc", "expires in 30 minutes", "If you didn't ask for it");
        assertThat(email.htmlBody()).contains("<h2>Reset your password</h2>", ">Choose a new password</a>",
                "href=\"https://app/reset?token=abc\"");
        assertThat(AccountEmails.emailChanged("ana@test.local", "a***@x.es", EN).htmlBody()).contains("is now <b>a***@x.es</b>");
        assertThat(AccountEmails.accountDeletionRequested("ana@test.local", "12 January 2027", 30, EN).textBody())
                .contains("on 12 January 2027 (30 days)", "If you don't change your mind");
    }

    @Test
    void theLanguageIsTheOneSavedInHerProfile() {
        UserAccount user = new UserAccount();
        assertThat(AccountEmails.localeOf(user)).isEqualTo(ES);
        UserProfile profile = new UserProfile();
        user.setProfile(profile);
        assertThat(AccountEmails.localeOf(user)).isEqualTo(ES);
        profile.setLocale("en");
        assertThat(AccountEmails.localeOf(user)).isEqualTo(EN);
    }
}
