package io.github.yagogefaell.asaltamontes.user.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;

import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;

class UserControllerIT extends AbstractIntegrationTest {

    @Autowired private JdbcTemplate jdbc;

    @Test
    void getMe_withToken_returnsOwnProfile() throws Exception {
        UserAccount user = testData.createUser();

        mockMvc.perform(get("/api/users/me").with(auth.bearer(user)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value(user.getUsername()));
    }

    @Test
    void getMe_withoutToken_isUnauthorized() throws Exception {
        mockMvc.perform(get("/api/users/me"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void getMe_ofAnOrdinaryUser_saysRoleUser() throws Exception {
        UserAccount user = testData.createUser();

        mockMvc.perform(get("/api/users/me").with(auth.bearer(user)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("USER"));
    }

    @Test
    void getMe_ofStaff_saysTheirRole() throws Exception {
        UserAccount moderator = withRole(testData.createUser(), "MODERATOR");
        UserAccount admin = withRole(testData.createUser(), "ADMIN");

        mockMvc.perform(get("/api/users/me").with(auth.bearer(moderator)))
                .andExpect(jsonPath("$.role").value("MODERATOR"));
        mockMvc.perform(get("/api/users/me").with(auth.bearer(admin)))
                .andExpect(jsonPath("$.role").value("ADMIN"));
    }

    @Test
    void getMe_afterADemotion_saysTheRoleOfTheDatabase() throws Exception {
        UserAccount user = withRole(testData.createUser(), "MODERATOR");
        withRole(user, "USER");

        mockMvc.perform(get("/api/users/me").with(auth.bearer(user)))
                .andExpect(jsonPath("$.role").value("USER"));
    }

    @Test
    void someoneElsesProfile_neverCarriesTheRole() throws Exception {
        UserAccount admin = withRole(testData.createUser(), "ADMIN");
        UserAccount viewer = testData.createUser();

        mockMvc.perform(get("/api/users/" + admin.getUsername()).with(auth.bearer(viewer)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").doesNotExist())
                .andExpect(jsonPath("$.accountType").doesNotExist());
    }

    @Test
    void getMe_withoutAChosenLanguage_saysNull() throws Exception {
        UserAccount user = testData.createUser();

        mockMvc.perform(get("/api/users/me").with(auth.bearer(user)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.locale").value(org.hamcrest.Matchers.nullValue()));
    }

    @Test
    void choosingALanguage_isSavedAndReturnedInHerProfile() throws Exception {
        UserAccount user = testData.createUser();

        mockMvc.perform(patch("/api/users/me").with(auth.bearer(user)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"locale\":\"en\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.locale").value("en"));
        mockMvc.perform(get("/api/users/me").with(auth.bearer(user)))
                .andExpect(jsonPath("$.locale").value("en"));
        // Changing something else keeps it
        mockMvc.perform(patch("/api/users/me").with(auth.bearer(user)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bio\":\"hola\"}"))
                .andExpect(jsonPath("$.locale").value("en"));
    }

    @Test
    void aLanguageWeDoNotHave_isRejectedAndNothingChanges() throws Exception {
        UserAccount user = testData.createUser();

        mockMvc.perform(patch("/api/users/me").with(auth.bearer(user)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"locale\":\"fr\",\"bio\":\"nueva\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/users/me").with(auth.bearer(user)))
                .andExpect(jsonPath("$.locale").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.bio").value(org.hamcrest.Matchers.not("nueva")));
    }

    @Test
    void someoneElsesProfile_neverCarriesTheLanguage() throws Exception {
        UserAccount other = testData.createUser();
        UserAccount viewer = testData.createUser();
        mockMvc.perform(patch("/api/users/me").with(auth.bearer(other)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"locale\":\"en\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/users/" + other.getUsername()).with(auth.bearer(viewer)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.locale").doesNotExist());
    }

    private UserAccount withRole(UserAccount user, String role) {
        jdbc.update("UPDATE users SET role = ? WHERE id = ?", role, user.getId());
        return user;
    }
}
