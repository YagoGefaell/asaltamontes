package io.github.yagogefaell.asaltamontes.auth.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.fasterxml.jackson.databind.JsonNode;

import jakarta.servlet.http.Cookie;
import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken;

import io.github.yagogefaell.asaltamontes.auth.dto.GoogleLoginResult;
import io.github.yagogefaell.asaltamontes.auth.invite.InviteService;
import io.github.yagogefaell.asaltamontes.auth.invite.RegistrationMode;
import io.github.yagogefaell.asaltamontes.auth.invite.RegistrationProperties;
import io.github.yagogefaell.asaltamontes.auth.repository.RefreshSessionRepository;
import io.github.yagogefaell.asaltamontes.auth.service.AccountDeletionService;
import io.github.yagogefaell.asaltamontes.auth.service.AuthService;
import io.github.yagogefaell.asaltamontes.infrastructure.google.GoogleAuthService;
import io.github.yagogefaell.asaltamontes.infrastructure.google.GoogleTokenVerifier;
import io.github.yagogefaell.asaltamontes.infrastructure.security.JwtProperties;
import io.github.yagogefaell.asaltamontes.infrastructure.security.JwtUtil;
import io.github.yagogefaell.asaltamontes.legal.LegalProperties;
import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.support.TestDataFactory;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import io.github.yagogefaell.asaltamontes.user.service.UserService;

/**
 * BUG-112: the first Google login of a new email creates nothing. It returns a signed, short-lived sign-up token and what
 * Google knows; the account is created by {@code POST /auth/google/complete}, with the same invitation, terms and username
 * rules as the normal sign-up. Shares the Spring context of the other ITs: mode and terms are switched on the beans.
 */
class GoogleSignupIT extends AbstractIntegrationTest {

    @Autowired private JdbcTemplate jdbc;
    @Autowired private RegistrationProperties registration;
    @Autowired private LegalProperties legal;
    @Autowired private UserService userService;
    @Autowired private AuthenticationManager authenticationManager;
    @Autowired private JwtUtil jwtUtil;
    @Autowired private JwtProperties jwtProperties;
    @Autowired private RefreshSessionRepository refreshSessions;
    @Autowired private io.github.yagogefaell.asaltamontes.push.repository.PushDeviceRepository pushDevices;
    @Autowired private AccountDeletionService deletionService;
    @Autowired private InviteService inviteService;
    @Autowired private AuthService authServiceBean;
    @Autowired private PlatformTransactionManager txManager;
    @Autowired private io.github.yagogefaell.asaltamontes.auth.service.EmailVerificationService emailVerification;

    private UserAccount admin;

    @BeforeEach
    void inviteOnlyWithTerms() {
        admin = existingAccount();
        jdbc.update("UPDATE users SET role = 'ADMIN' WHERE id = ?", admin.getId());
        registration.setMode(RegistrationMode.INVITE_ONLY);
        legal.setRequireAcceptance(true);
    }

    @AfterEach
    void backToOpen() {
        registration.setMode(RegistrationMode.OPEN);
        legal.setRequireAcceptance(false);
    }

    // ---------------------------------------------------------------- the first login

    @Test
    void newEmail_returnsAPendingSignup_andCreatesNothing() {
        String email = newEmail();

        GoogleLoginResult result = googleLogin(email);

        assertThat(result.tokens()).isNull();
        var pending = result.pending();
        assertThat(pending.signupRequired()).isTrue();
        assertThat(pending.email()).isEqualTo(email);
        assertThat(pending.fullName()).isEqualTo("Gema Google");
        assertThat(pending.suggestedUsername()).isEqualTo("gema");
        assertThat(pending.signupToken()).isNotBlank();
        assertThat(countByEmail(email)).isZero();
    }

    @Test
    void theSuggestedUsernameIsFree() {
        String original = admin.getUsername();
        jdbc.update("UPDATE users SET username = 'gema' WHERE id = ?", admin.getId());
        try {
            assertThat(googleLogin(newEmail()).pending().suggestedUsername()).isEqualTo("gema1");
        } finally {
            jdbc.update("UPDATE users SET username = ? WHERE id = ?", original, admin.getId());
        }
    }

    @Test
    void theSignupTokenIsNotAnAccessToken() throws Exception {
        String token = googleLogin(newEmail()).pending().signupToken();

        mockMvc.perform(get("/api/users/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isUnauthorized());
        // nor does it refresh a session
        mockMvc.perform(post("/auth/refresh").cookie(new jakarta.servlet.http.Cookie("refreshToken", token)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void existingAccount_entersAsAlways_withoutInviteOrTerms_andConsumesNothing() throws Exception {
        UserAccount ana = existingAccount();
        JsonNode invite = createInvite(1);

        GoogleLoginResult result = googleLogin(ana.getEmail());

        assertThat(result.pending()).isNull();
        assertThat(result.tokens().accessToken()).isNotBlank();
        assertThat(jdbc.queryForObject("SELECT terms_version FROM users WHERE id = ?", String.class, ana.getId())).isNull();
        assertThat(usedCount(invite)).isZero();
    }

    // ---------------------------------------------------------------- BUG-083: someone else's pre-registration

    @Test
    void unverifiedAccountWithPassword_isClaimedByGoogle_andTheOtherPersonLosesEverything() throws Exception {
        UserAccount squatter = existingAccount();
        Cookie theirSession = loginCookie(squatter);
        jdbc.update("INSERT INTO push_devices (public_id, user_id, channel, platform, token, p256dh, auth, label, created_at, last_used_at) "
                + "VALUES (gen_random_uuid(), ?, 'WEB_PUSH', 'WEB', ?, 'k', 'a', 'Their phone', now(), now())",
                squatter.getId(), "https://fcm.googleapis.com/fcm/send/" + squatter.getId());
        mockMvc.perform(post("/api/users/me/email-change").with(auth.bearer(squatter)).contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("newEmail", newEmail(), "currentPassword", TestDataFactory.DEFAULT_PASSWORD))))
                .andExpect(status().is2xxSuccessful());

        GoogleLoginResult result = googleLogin(squatter.getEmail());

        assertThat(result.tokens().accessToken()).isNotBlank();
        assertThat(jdbc.queryForObject("SELECT is_verified FROM users WHERE id = ?", Boolean.class, squatter.getId())).isTrue();
        assertThat(jdbc.queryForObject("SELECT password_hash FROM users WHERE id = ?", String.class, squatter.getId())).isNull();
        login(squatter.getUsername(), TestDataFactory.DEFAULT_PASSWORD).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/auth/refresh").cookie(theirSession)).andExpect(status().isUnauthorized());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM push_devices WHERE user_id = ?", Integer.class, squatter.getId())).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM account_tokens WHERE user_id = ?", Integer.class,
                squatter.getId())).isZero();
        // Her own new session works
        mockMvc.perform(post("/auth/refresh").cookie(new Cookie("refreshToken", result.tokens().refreshToken()))).andExpect(status().isOk());
    }

    @Test
    void unverifiedAccountPendingDeletion_isRecoveredAndClaimed() throws Exception {
        UserAccount squatter = existingAccount();
        jdbc.update("UPDATE users SET deletion_requested_at = now() - interval '1 day' WHERE id = ?", squatter.getId());

        googleLogin(squatter.getEmail());

        assertThat(jdbc.queryForObject("SELECT password_hash FROM users WHERE id = ?", String.class, squatter.getId())).isNull();
        assertThat(jdbc.queryForObject("SELECT is_verified FROM users WHERE id = ?", Boolean.class, squatter.getId())).isTrue();
        assertThat(jdbc.queryForObject("SELECT deletion_requested_at FROM users WHERE id = ?", java.sql.Timestamp.class, squatter.getId())).isNull();
        login(squatter.getUsername(), TestDataFactory.DEFAULT_PASSWORD).andExpect(status().isUnauthorized());
        assertThat(mail.sentTo(squatter.getEmail())).anySatisfy(sent -> assertThat(sent.subject()).contains("entra ahora con Google"));
    }

    @Test
    void verifiedAccountWithPassword_keepsItsPasswordAndSessions() throws Exception {
        UserAccount ana = existingAccount();
        jdbc.update("UPDATE users SET is_verified = true WHERE id = ?", ana.getId());
        Cookie session = loginCookie(ana);

        googleLogin(ana.getEmail());

        login(ana.getUsername(), TestDataFactory.DEFAULT_PASSWORD).andExpect(status().isOk());
        mockMvc.perform(post("/auth/refresh").cookie(session)).andExpect(status().isOk());
    }

    @Test
    void suspendedUnverifiedAccount_isNotClaimed() throws Exception {
        UserAccount ana = existingAccount();
        jdbc.update("UPDATE users SET suspended_permanently = true WHERE id = ?", ana.getId());

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> googleLogin(ana.getEmail()))
                .isInstanceOf(io.github.yagogefaell.asaltamontes.common.exceptions.InvalidTokenException.class);

        assertThat(jdbc.queryForObject("SELECT password_hash FROM users WHERE id = ?", String.class, ana.getId())).isNotNull();
        assertThat(jdbc.queryForObject("SELECT is_verified FROM users WHERE id = ?", Boolean.class, ana.getId())).isFalse();
    }

    // ---------------------------------------------------------------- completing

    @Test
    void complete_withInviteAndTerms_createsTheVerifiedAccountWithoutPassword_andRedeems() throws Exception {
        JsonNode invite = createInvite(1);
        String email = newEmail();
        String username = testData.uniqueName("gema");

        complete(googleLogin(email).pending().signupToken(), username, "Gema Real", invite.get("code").asText(), legal.getTermsVersion())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header().string(HttpHeaders.SET_COOKIE,
                        org.hamcrest.Matchers.containsString("refreshToken=")));

        Map<String, Object> row = jdbc.queryForMap(
                "SELECT username, password_hash, is_verified, terms_version, terms_accepted_at FROM users WHERE lower(email) = ?", email);
        assertThat(row.get("username")).isEqualTo(username);
        assertThat(row.get("password_hash")).isNull();
        assertThat(row.get("is_verified")).isEqualTo(true);
        assertThat(row.get("terms_version")).isEqualTo(legal.getTermsVersion());
        assertThat(row.get("terms_accepted_at")).isNotNull();
        assertThat(jdbc.queryForObject("""
                SELECT p.full_name FROM user_profiles p JOIN users u ON u.id = p.user_id WHERE lower(u.email) = ?
                """, String.class, email)).isEqualTo("Gema Real");
        assertThat(jdbc.queryForObject("""
                SELECT p.event_visibility FROM user_profiles p JOIN users u ON u.id = p.user_id WHERE lower(u.email) = ?
                """, String.class, email)).isEqualTo("FOLLOWERS");
        assertThat(usedCount(invite)).isEqualTo(1);
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM invite_redemptions r JOIN users u ON u.id = r.user_id WHERE lower(u.email) = ?
                """, Integer.class, email)).isEqualTo(1);
        assertThat(mail.sentTo(email)).isEmpty();
    }

    @Test
    void complete_takesTheEmailFromTheToken_notFromTheBody() throws Exception {
        JsonNode invite = createInvite(1);
        String email = newEmail();
        Map<String, Object> body = body(googleLogin(email).pending().signupToken(), testData.uniqueName("gema"), "Gema Real",
                invite.get("code").asText(), legal.getTermsVersion());
        body.put("email", "someone.else@gmail.test");

        mockMvc.perform(post("/auth/google/complete").contentType(MediaType.APPLICATION_JSON).content(json(body)))
                .andExpect(status().isCreated());

        assertThat(countByEmail(email)).isEqualTo(1);
        assertThat(countByEmail("someone.else@gmail.test")).isZero();
    }

    @Test
    void complete_withoutOrWithABadInvite_isRejected_andNothingIsCreated() throws Exception {
        String email = newEmail();
        String token = googleLogin(email).pending().signupToken();

        for (String code : new String[] {null, "  ", "ABCDEFGHJK"}) {
            complete(token, testData.uniqueName("gema"), "Gema Real", code, legal.getTermsVersion())
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVITE_INVALID"));
        }
        assertThat(countByEmail(email)).isZero();
    }

    @Test
    void complete_withoutTheCurrentTerms_isRejected_andTheInviteIsNotSpent() throws Exception {
        JsonNode invite = createInvite(1);
        String email = newEmail();
        String token = googleLogin(email).pending().signupToken();

        for (String terms : new String[] {null, "  ", "2020-01-01"}) {
            complete(token, testData.uniqueName("gema"), "Gema Real", invite.get("code").asText(), terms)
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("TERMS_REQUIRED"));
        }
        assertThat(countByEmail(email)).isZero();
        assertThat(usedCount(invite)).isZero();
    }

    @Test
    void complete_withATakenOrInvalidUsername_isRejected_andTheInviteIsNotSpent() throws Exception {
        JsonNode invite = createInvite(1);
        String email = newEmail();
        String token = googleLogin(email).pending().signupToken();
        String code = invite.get("code").asText();

        complete(token, admin.getUsername(), "Gema Real", code, legal.getTermsVersion())
                .andExpect(status().isConflict()).andExpect(jsonPath("$.errors.username").value("Username ya registrado"));
        complete(token, "no valido!", "Gema Real", code, legal.getTermsVersion())
                .andExpect(status().isBadRequest());
        complete(token, "ab", "Gema Real", code, legal.getTermsVersion())
                .andExpect(status().isBadRequest());
        complete(token, testData.uniqueName("gema"), "1234", code, legal.getTermsVersion())
                .andExpect(status().isBadRequest());

        assertThat(countByEmail(email)).isZero();
        assertThat(usedCount(invite)).isZero();
    }

    @Test
    void complete_inOpenMode_needsNoInvite_butStillTheTerms() throws Exception {
        registration.setMode(RegistrationMode.OPEN);
        String email = newEmail();
        String token = googleLogin(email).pending().signupToken();

        complete(token, testData.uniqueName("gema"), "Gema Real", null, null)
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("TERMS_REQUIRED"));
        complete(token, testData.uniqueName("gema"), "Gema Real", null, legal.getTermsVersion())
                .andExpect(status().isCreated());

        assertThat(countByEmail(email)).isEqualTo(1);
    }

    // ---------------------------------------------------------------- the token

    @Test
    void complete_withAMissingTamperedExpiredOrForeignToken_is400_andNothingIsCreated() throws Exception {
        JsonNode invite = createInvite(1);
        String code = invite.get("code").asText();
        String email = newEmail();
        String good = googleLogin(email).pending().signupToken();
        String tampered = good.substring(0, good.length() - 3) + (good.endsWith("AAA") ? "BBB" : "AAA");
        String expired = jwtUtil.generateGoogleSignupToken("sub", email, null, -1_000);
        // A token signed with another key is also refused, and so is any other kind of our own tokens
        String access = jwtUtil.generateAccessToken(admin.getId());
        String refresh = jwtUtil.generateRefreshToken(admin.getId(), "jti");

        for (String token : new String[] {null, "", "not-a-jwt", tampered, expired, access, refresh}) {
            complete(token, testData.uniqueName("gema"), "Gema Real", code, legal.getTermsVersion())
                    .andExpect(status().isBadRequest());
        }
        complete(tampered, testData.uniqueName("gema"), "Gema Real", code, legal.getTermsVersion())
                .andExpect(jsonPath("$.code").value("GOOGLE_SIGNUP_INVALID"));
        complete(expired, testData.uniqueName("gema"), "Gema Real", code, legal.getTermsVersion())
                .andExpect(jsonPath("$.code").value("GOOGLE_SIGNUP_INVALID"));
        assertThat(countByEmail(email)).isZero();
        assertThat(usedCount(invite)).isZero();
    }

    @Test
    void theToken_cannotBeUsedTwice_andCannotTakeOverAnExistingAccount() throws Exception {
        JsonNode invite = createInvite(2);
        String code = invite.get("code").asText();
        String email = newEmail();
        String token = googleLogin(email).pending().signupToken();

        complete(token, testData.uniqueName("gema"), "Gema Real", code, legal.getTermsVersion()).andExpect(status().isCreated());
        complete(token, testData.uniqueName("gema"), "Gema Real", code, legal.getTermsVersion()).andExpect(status().isConflict());

        assertThat(countByEmail(email)).isEqualTo(1);
        assertThat(usedCount(invite)).isEqualTo(1);

        // a token for an email that got an account by another way (password sign-up) creates nothing either
        UserAccount ana = existingAccount();
        String forAna = jwtUtil.generateGoogleSignupToken("sub", ana.getEmail(), null);
        complete(forAna, testData.uniqueName("gema"), "Gema Real", code, legal.getTermsVersion()).andExpect(status().isConflict());
        assertThat(countByEmail(ana.getEmail())).isEqualTo(1);
    }

    @Test
    void twoSimultaneousCompletionsOfTheSameToken_createOneAccount_andBurnOneUse() throws Exception {
        JsonNode invite = createInvite(2);
        String code = invite.get("code").asText();
        String email = newEmail();
        String token = googleLogin(email).pending().signupToken();
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch go = new CountDownLatch(1);
        List<Integer> statuses = new ArrayList<>();
        try {
            List<Future<Integer>> results = new ArrayList<>();
            for (int i = 0; i < 2; i++) {
                String username = testData.uniqueName("gema");
                results.add(pool.submit(() -> {
                    go.await();
                    return complete(token, username, "Gema Real", code, legal.getTermsVersion()).andReturn().getResponse().getStatus();
                }));
            }
            go.countDown();
            for (Future<Integer> f : results) {
                statuses.add(f.get());
            }
        } finally {
            pool.shutdownNow();
        }

        assertThat(statuses).containsExactlyInAnyOrder(201, 409); // neither fails with a 500
        assertThat(countByEmail(email)).isEqualTo(1);
        assertThat(usedCount(invite)).isEqualTo(1);
    }

    // ---------------------------------------------------------------- Google outside any transaction (BUG-91)

    @Test
    void callsToGoogleRunOutsideAnyTransaction() {
        String email = newEmail();
        List<Boolean> activeDuringCalls = new ArrayList<>();
        GoogleAuthService exchange = mock(GoogleAuthService.class);
        GoogleTokenVerifier verifier = mock(GoogleTokenVerifier.class);
        GoogleIdToken.Payload payload = new GoogleIdToken.Payload();
        payload.setEmail(email);
        payload.setEmailVerified(true);
        when(exchange.exchangeCodeForIdToken("oauth-code")).thenAnswer(inv -> {
            activeDuringCalls.add(org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive());
            Thread.sleep(200); // slow Google
            return "id-token";
        });
        when(verifier.verify("id-token")).thenAnswer(inv -> {
            activeDuringCalls.add(org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive());
            return payload;
        });
        // The real (proxied) bean, with only the Google collaborators swapped, so a class-level @Transactional would show up
        Object target = org.springframework.test.util.AopTestUtils.getUltimateTargetObject(authServiceBean);
        Object oldExchange = org.springframework.test.util.ReflectionTestUtils.getField(target, "googleAuthService");
        Object oldVerifier = org.springframework.test.util.ReflectionTestUtils.getField(target, "googleTokenVerifier");
        org.springframework.test.util.ReflectionTestUtils.setField(target, "googleAuthService", exchange);
        org.springframework.test.util.ReflectionTestUtils.setField(target, "googleTokenVerifier", verifier);
        GoogleLoginResult result;
        try {
            result = authServiceBean.googleLogin("oauth-code");
        } finally {
            org.springframework.test.util.ReflectionTestUtils.setField(target, "googleAuthService", oldExchange);
            org.springframework.test.util.ReflectionTestUtils.setField(target, "googleTokenVerifier", oldVerifier);
        }

        assertThat(activeDuringCalls).containsExactly(false, false);
        assertThat(result.pending()).isNotNull();
        assertThat(countByEmail(email)).isZero();
    }

    // ---------------------------------------------------------------- helpers

    /** TestDataFactory signs up through the overload without terms, so it needs the requirement off for a moment. */
    private UserAccount existingAccount() {
        boolean required = legal.isRequireAcceptance();
        legal.setRequireAcceptance(false);
        try {
            return testData.createUser();
        } finally {
            legal.setRequireAcceptance(required);
        }
    }

    private ResultActions login(String username, String password) throws Exception {
        return mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("username", username, "password", password))));
    }

    private Cookie loginCookie(UserAccount user) throws Exception {
        String setCookie = login(user.getUsername(), TestDataFactory.DEFAULT_PASSWORD).andExpect(status().isOk())
                .andReturn().getResponse().getHeader(HttpHeaders.SET_COOKIE);
        return new Cookie("refreshToken", setCookie.substring(setCookie.indexOf('=') + 1, setCookie.indexOf(';')));
    }

    private String newEmail() {
        return testData.uniqueName("g") + "@gmail.test";
    }

    /** A real AuthService with Google stubbed (the OAuth exchange needs the network), called like the controller does. */
    private GoogleLoginResult googleLogin(String email) {
        GoogleAuthService exchange = mock(GoogleAuthService.class);
        GoogleTokenVerifier verifier = mock(GoogleTokenVerifier.class);
        GoogleIdToken.Payload payload = new GoogleIdToken.Payload();
        payload.setEmail(email);
        payload.setEmailVerified(true);
        payload.setSubject("google-sub-" + email);
        payload.set("name", "Gema Google");
        payload.set("given_name", "Gema");
        when(exchange.exchangeCodeForIdToken("oauth-code")).thenReturn("id-token");
        when(verifier.verify("id-token")).thenReturn(payload);
        return new AuthService(userService, authenticationManager, verifier, exchange, jwtUtil, jwtProperties,
                refreshSessions, pushDevices, deletionService, inviteService, emailVerification, new TransactionTemplate(txManager))
                .googleLogin("oauth-code");
    }

    private Map<String, Object> body(String token, String username, String fullName, String inviteCode, String terms) {
        Map<String, Object> body = new HashMap<>();
        body.put("signupToken", token);
        body.put("username", username);
        body.put("fullName", fullName);
        body.put("inviteCode", inviteCode);
        body.put("acceptedTermsVersion", terms);
        return body;
    }

    private ResultActions complete(String token, String username, String fullName, String inviteCode, String terms) throws Exception {
        return mockMvc.perform(post("/auth/google/complete").contentType(MediaType.APPLICATION_JSON)
                .content(json(body(token, username, fullName, inviteCode, terms))));
    }

    private JsonNode createInvite(int maxUses) throws Exception {
        return objectMapper.readTree(mockMvc.perform(post("/api/admin/invites").with(auth.bearer(admin))
                .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("maxUses", maxUses))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
    }

    private int usedCount(JsonNode invite) {
        return jdbc.queryForObject("SELECT used_count FROM invite_codes WHERE public_id = ?::uuid", Integer.class, invite.get("id").asText());
    }

    private int countByEmail(String email) {
        return jdbc.queryForObject("SELECT count(*) FROM users WHERE lower(email) = ?", Integer.class, email);
    }
}
