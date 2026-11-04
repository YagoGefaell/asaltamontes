package io.github.yagogefaell.asaltamontes.auth.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken;

import io.github.yagogefaell.asaltamontes.auth.invite.InviteService;
import io.github.yagogefaell.asaltamontes.auth.repository.RefreshSessionRepository;
import io.github.yagogefaell.asaltamontes.auth.service.AccountDeletionService;
import io.github.yagogefaell.asaltamontes.auth.service.AuthService;
import io.github.yagogefaell.asaltamontes.common.exceptions.TermsNotAcceptedException;
import io.github.yagogefaell.asaltamontes.infrastructure.google.GoogleAuthService;
import io.github.yagogefaell.asaltamontes.infrastructure.google.GoogleTokenVerifier;
import io.github.yagogefaell.asaltamontes.infrastructure.security.JwtProperties;
import io.github.yagogefaell.asaltamontes.infrastructure.security.JwtUtil;
import io.github.yagogefaell.asaltamontes.legal.LegalProperties;
import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.user.service.UserService;

/**
 * T25c: sign-up must carry the version of the terms in force, and the account keeps it with the date. Shares the Spring
 * context of the other ITs: the requirement is switched on the bean inside each test and back off afterwards.
 */
class LegalAcceptanceIT extends AbstractIntegrationTest {

    @Autowired private JdbcTemplate jdbc;
    @Autowired private LegalProperties legal;
    @Autowired private UserService userService;
    @Autowired private AuthenticationManager authenticationManager;
    @Autowired private JwtUtil jwtUtil;
    @Autowired private JwtProperties jwtProperties;
    @Autowired private RefreshSessionRepository refreshSessions;
    @Autowired private AccountDeletionService deletionService;
    @Autowired private InviteService inviteService;
    @Autowired private PlatformTransactionManager txManager;

    @BeforeEach
    void required() {
        legal.setRequireAcceptance(true);
    }

    @AfterEach
    void notRequired() {
        legal.setRequireAcceptance(false);
    }

    @Test
    void frontAndBackendAgreeOnTheTermsVersion() throws Exception {
        // maven runs from backend/; the front keeps its copy in legalDocuments.js (see the comment there)
        String js = java.nio.file.Files.readString(java.nio.file.Path.of("../frontend/src/features/legal/legalDocuments.js"));
        var m = java.util.regex.Pattern.compile("TERMS_VERSION = \"([^\"]+)\"").matcher(js);
        assertThat(m.find()).isTrue();
        assertThat(m.group(1)).isEqualTo(legal.getTermsVersion());
    }

    @Test
    void versions_isPublic_andOnlyTellsTheVersion() throws Exception {
        mockMvc.perform(get("/api/legal/versions")).andExpect(status().isOk())
                .andExpect(jsonPath("$.termsVersion").value(legal.getTermsVersion()))
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void register_withoutTheVersion_isRejected_andCreatesNothing() throws Exception {
        String username = testData.uniqueName("noterms");
        register(username, null).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("TERMS_REQUIRED"));
        register(username, "  ").andExpect(status().isBadRequest());
        assertThat(count(username)).isZero();
    }

    @Test
    void register_withAnOldOrInventedVersion_isRejected() throws Exception {
        String username = testData.uniqueName("oldterms");
        register(username, "2020-01-01").andExpect(status().isBadRequest());
        register(username, "x".repeat(40)).andExpect(status().isBadRequest());
        assertThat(count(username)).isZero();
    }

    @Test
    void register_withTheCurrentVersion_keepsVersionAndDate() throws Exception {
        String username = testData.uniqueName("terms");
        register(username, legal.getTermsVersion()).andExpect(status().isCreated());

        Map<String, Object> row = jdbc.queryForMap("SELECT terms_version, terms_accepted_at FROM users WHERE username = ?", username);
        assertThat(row.get("terms_version")).isEqualTo(legal.getTermsVersion());
        assertThat(row.get("terms_accepted_at")).isNotNull();
    }

    @Test
    void google_newEmail_needsTheCurrentVersion_andKeepsIt() {
        String email = testData.uniqueName("g") + "@gmail.test";
        AuthService service = googleAuthService(email);

        assertThatThrownBy(() -> inTx(() -> service.googleLogin("oauth-code", null, null))).isInstanceOf(TermsNotAcceptedException.class);
        assertThatThrownBy(() -> inTx(() -> service.googleLogin("oauth-code", null, "2020-01-01"))).isInstanceOf(TermsNotAcceptedException.class);
        assertThat(countByEmail(email)).isZero();

        inTx(() -> service.googleLogin("oauth-code", null, legal.getTermsVersion()));
        assertThat(jdbc.queryForObject("SELECT terms_version FROM users WHERE lower(email) = ?", String.class, email))
                .isEqualTo(legal.getTermsVersion());
        assertThat(jdbc.queryForObject("SELECT terms_accepted_at IS NOT NULL FROM users WHERE lower(email) = ?", Boolean.class, email)).isTrue();
    }

    @Test
    void google_existingAccount_entersWithoutAcceptingAnything() {
        var existing = existingAccount();
        AuthService service = googleAuthService(existing.getEmail());

        inTx(() -> service.googleLogin("oauth-code", null, null));

        assertThat(jdbc.queryForObject("SELECT terms_version FROM users WHERE id = ?", String.class, existing.getId())).isNull();
    }

    @Test
    void accountsCreatedBeforeThisFeature_haveNoVersion() {
        var existing = existingAccount();
        assertThat(jdbc.queryForObject("SELECT terms_accepted_at FROM users WHERE id = ?", java.sql.Timestamp.class, existing.getId())).isNull();
    }

    // ---------------------------------------------------------------- helpers

    /** TestDataFactory signs up through the old overload (no version), so it needs the requirement off for a moment. */
    private io.github.yagogefaell.asaltamontes.user.domain.UserAccount existingAccount() {
        legal.setRequireAcceptance(false);
        try {
            return testData.createUser();
        } finally {
            legal.setRequireAcceptance(true);
        }
    }

    private ResultActions register(String username, String version) throws Exception {
        Map<String, Object> body = new HashMap<>();
        body.put("fullName", "Ana Perez");
        body.put("username", username);
        body.put("email", username + "@example.com");
        body.put("password", "password123");
        body.put("confirmPassword", "password123");
        body.put("acceptedTermsVersion", version);
        return mockMvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON).content(json(body)));
    }

    private AuthService googleAuthService(String email) {
        GoogleAuthService exchange = mock(GoogleAuthService.class);
        GoogleTokenVerifier verifier = mock(GoogleTokenVerifier.class);
        GoogleIdToken.Payload payload = new GoogleIdToken.Payload();
        payload.setEmail(email);
        payload.setEmailVerified(true);
        payload.set("name", "Gema Google");
        payload.set("given_name", "Gema");
        when(exchange.exchangeCodeForIdToken("oauth-code")).thenReturn("id-token");
        when(verifier.verify("id-token")).thenReturn(payload);
        return new AuthService(userService, authenticationManager, verifier, exchange, jwtUtil, jwtProperties,
                refreshSessions, deletionService, inviteService, new TransactionTemplate(txManager));
    }

    private <T> T inTx(java.util.function.Supplier<T> work) {
        return new TransactionTemplate(txManager).execute(status -> work.get());
    }

    private int count(String username) {
        return jdbc.queryForObject("SELECT count(*) FROM users WHERE username = ?", Integer.class, username);
    }

    private int countByEmail(String email) {
        return jdbc.queryForObject("SELECT count(*) FROM users WHERE lower(email) = ?", Integer.class, email);
    }
}
