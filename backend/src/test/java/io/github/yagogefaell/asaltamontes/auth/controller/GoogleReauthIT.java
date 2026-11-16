package io.github.yagogefaell.asaltamontes.auth.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import com.fasterxml.jackson.databind.JsonNode;

import io.github.yagogefaell.asaltamontes.infrastructure.google.GoogleProperties;
import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;

/**
 * T24e: the first step of the Google confirmation of an account deletion. The checks of the code itself (nonce, auth_time,
 * account) are in GoogleReauthServiceTest; this covers the endpoint, the migration of the token purpose and the storage.
 */
class GoogleReauthIT extends AbstractIntegrationTest {

    private static final String START = "/api/users/me/deletion/google-reauth";

    @Autowired private JdbcTemplate jdbc;
    @Autowired private GoogleProperties google;

    private String previousRedirect;
    private String previousClientId;

    @BeforeEach
    void configure() {
        previousRedirect = google.getReauthRedirectUri();
        previousClientId = google.getClientId();
        google.setClientId("test-client-id");
        google.setReauthRedirectUri("https://app.example.org/settings/delete-account/google-return");
    }

    @AfterEach
    void restore() {
        google.setReauthRedirectUri(previousRedirect);
        google.setClientId(previousClientId);
    }

    @Test
    void start_forAnAccountWithoutPassword_returnsTheGoogleUrlAndStoresOnlyTheHashOfTheNonce() throws Exception {
        UserAccount ana = googleOnly();

        JsonNode body = json(mockMvc.perform(post(START).with(auth.bearer(ana))).andExpect(status().isOk())
                .andExpect(jsonPath("$.state").isNotEmpty()).andReturn().getResponse().getContentAsString());

        String url = body.get("url").asText();
        assertThat(url).startsWith("https://accounts.google.com/o/oauth2/v2/auth?")
                .contains("prompt=login", "max_age=0", "client_id=test-client-id", "state=" + body.get("state").asText());
        String nonce = url.replaceAll(".*[?&]nonce=([^&]+).*", "$1");
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT token_hash FROM account_tokens WHERE user_id = ? AND purpose = 'GOOGLE_REAUTH'", ana.getId());
        assertThat(rows).hasSize(1);
        assertThat(rows.get(0).get("token_hash").toString()).isNotEqualTo(nonce);

        // A second start replaces the previous nonce: one live nonce per user
        mockMvc.perform(post(START).with(auth.bearer(ana))).andExpect(status().isOk());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM account_tokens WHERE user_id = ? AND purpose = 'GOOGLE_REAUTH'",
                Integer.class, ana.getId())).isEqualTo(1);
    }

    @Test
    void start_forAnAccountWithPassword_isRefused_andNeedsLogin() throws Exception {
        UserAccount withPassword = testData.createUser();

        mockMvc.perform(post(START).with(auth.bearer(withPassword))).andExpect(status().isConflict());
        mockMvc.perform(post(START)).andExpect(status().isUnauthorized());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM account_tokens WHERE user_id = ?", Integer.class, withPassword.getId()))
                .isZero();
    }

    @Test
    void start_isOffWithoutARedirectUri() throws Exception {
        google.setReauthRedirectUri("");

        mockMvc.perform(post(START).with(auth.bearer(googleOnly()))).andExpect(status().isConflict());
    }

    private UserAccount googleOnly() {
        UserAccount user = testData.createUser();
        jdbc.update("UPDATE users SET password_hash = NULL WHERE id = ?", user.getId());
        return user;
    }

    private JsonNode json(String body) throws Exception {
        return new com.fasterxml.jackson.databind.ObjectMapper().readTree(body);
    }
}
