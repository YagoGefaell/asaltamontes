package io.github.yagogefaell.asaltamontes.common.i18n;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;

import io.github.yagogefaell.asaltamontes.auth.dto.LoginRequest;
import io.github.yagogefaell.asaltamontes.auth.dto.RegisterRequest;
import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;

/** T131c: the errors of the server in the language of the request (Accept-Language), Spanish without one. */
class ServerLanguageIT extends AbstractIntegrationTest {

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void aDomainError_isInEnglishWithAcceptLanguageEn_andInSpanishWithoutIt() throws Exception {
        UserAccount ana = testData.createUser();
        String body = json(Map.of("locale", "xx"));

        mockMvc.perform(patch("/api/users/me").with(auth.bearer(ana)).contentType(MediaType.APPLICATION_JSON).content(body)
                        .header(HttpHeaders.ACCEPT_LANGUAGE, "en-GB,en;q=0.9"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Language not available"));
        mockMvc.perform(patch("/api/users/me").with(auth.bearer(ana)).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Idioma no disponible"));
        // A language the app does not have is Spanish
        mockMvc.perform(patch("/api/users/me").with(auth.bearer(ana)).contentType(MediaType.APPLICATION_JSON).content(body)
                        .header(HttpHeaders.ACCEPT_LANGUAGE, "fr-FR"))
                .andExpect(jsonPath("$.detail").value("Idioma no disponible"));
    }

    /** D-012: in English too, one text whether the user does not exist or the password is wrong. */
    @Test
    void theLoginError_isTheSameForAnUnknownUserAndAWrongPassword_inEnglish() throws Exception {
        UserAccount ana = testData.createUser();
        String message = "The username or password is not correct";

        mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON).header(HttpHeaders.ACCEPT_LANGUAGE, "en")
                        .content(json(new LoginRequest(ana.getUsername(), "wrong-password"))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value(message));
        mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON).header(HttpHeaders.ACCEPT_LANGUAGE, "en")
                        .content(json(new LoginRequest("nobody_here", "wrong-password"))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value(message));
    }

    @Test
    void fieldErrors_ofTheFormAndOfTheService_areInEnglish() throws Exception {
        mockMvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON).header(HttpHeaders.ACCEPT_LANGUAGE, "en")
                        .content(json(new RegisterRequest("A1", ".ana", "not-an-email", "short", "short"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.email").value("Invalid email format"))
                .andExpect(jsonPath("$.errors.password").value("Must be between 8 and 100 characters"));

        UserAccount ana = testData.createUser();
        mockMvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON).header(HttpHeaders.ACCEPT_LANGUAGE, "en")
                        .content(json(new RegisterRequest("Ana Otra", ana.getUsername(), testData.uniqueName("u") + "@test.local",
                                "password123", "password123"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errors.username").value("Username already taken"))
                .andExpect(jsonPath("$.detail").value("Username already taken"));
    }

    @Test
    void withoutASession_theSecurityAnswerFollowsTheLanguageToo() throws Exception {
        mockMvc.perform(get("/api/users/me").header(HttpHeaders.ACCEPT_LANGUAGE, "en"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Not signed in"));
        mockMvc.perform(get("/api/users/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("No autenticado"));
    }

    @Test
    void accountEmails_goInTheLanguageSavedInHerProfile() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        jdbc.update("UPDATE user_profiles SET locale = 'en' WHERE user_id = ?", ana.getId());

        for (UserAccount user : new UserAccount[] {ana, bea}) {
            mockMvc.perform(post("/auth/forgot-password").contentType(MediaType.APPLICATION_JSON)
                            .content(json(Map.of("email", user.getEmail()))))
                    .andExpect(status().is2xxSuccessful());
        }

        assertThat(mail.sentTo(ana.getEmail())).last().satisfies(email ->
                assertThat(email.subject()).isEqualTo("Reset your Asaltamontes Female password"));
        assertThat(mail.sentTo(bea.getEmail())).last().satisfies(email ->
                assertThat(email.subject()).isEqualTo("Restablece tu contraseña de Asaltamontes Female"));
    }
}
