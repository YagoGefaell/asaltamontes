package io.github.yagogefaell.asaltamontes.auth.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.fasterxml.jackson.databind.JsonNode;
import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken;

import io.github.yagogefaell.asaltamontes.auth.dto.RegisterRequest;
import io.github.yagogefaell.asaltamontes.auth.invite.InviteService;
import io.github.yagogefaell.asaltamontes.auth.invite.RegistrationMode;
import io.github.yagogefaell.asaltamontes.auth.invite.RegistrationProperties;
import io.github.yagogefaell.asaltamontes.auth.repository.RefreshSessionRepository;
import io.github.yagogefaell.asaltamontes.auth.service.AccountDeletionService;
import io.github.yagogefaell.asaltamontes.auth.service.AuthService;
import io.github.yagogefaell.asaltamontes.common.exceptions.InvalidInviteException;
import io.github.yagogefaell.asaltamontes.common.exceptions.InviteRequiredException;
import io.github.yagogefaell.asaltamontes.infrastructure.google.GoogleAuthService;
import io.github.yagogefaell.asaltamontes.infrastructure.google.GoogleTokenVerifier;
import io.github.yagogefaell.asaltamontes.infrastructure.security.JwtProperties;
import io.github.yagogefaell.asaltamontes.infrastructure.security.JwtUtil;
import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import io.github.yagogefaell.asaltamontes.user.service.UserService;

/**
 * T25a: invitation codes and registration mode. Shares the Spring context of the other ITs: the mode is switched on the
 * bean (INVITE_ONLY inside each test, back to OPEN afterwards), not with a new context.
 */
class InviteCodesIT extends AbstractIntegrationTest {

    private static final String NEUTRAL = "Código no válido o caducado";

    @Autowired private JdbcTemplate jdbc;
    @Autowired private RegistrationProperties registration;
    @Autowired private UserService userService;
    @Autowired private AuthenticationManager authenticationManager;
    @Autowired private JwtUtil jwtUtil;
    @Autowired private JwtProperties jwtProperties;
    @Autowired private RefreshSessionRepository refreshSessions;
    @Autowired private AccountDeletionService deletionService;
    @Autowired private InviteService inviteService;
    @Autowired private AuthService authServiceBean;
    @Autowired private PlatformTransactionManager txManager;

    private UserAccount admin;

    @BeforeEach
    void inviteOnly() {
        registration.setMode(RegistrationMode.INVITE_ONLY);
        admin = staff("ADMIN");
    }

    @AfterEach
    void backToOpen() {
        registration.setMode(RegistrationMode.OPEN);
    }

    // ---------------------------------------------------------------- mode

    @Test
    void registrationMode_isPublic_andOnlyTellsTheMode() throws Exception {
        mockMvc.perform(get("/auth/registration-mode")).andExpect(status().isOk())
                .andExpect(jsonPath("$.mode").value("INVITE_ONLY")).andExpect(jsonPath("$.length()").value(1));
        registration.setMode(RegistrationMode.OPEN);
        mockMvc.perform(get("/auth/registration-mode")).andExpect(jsonPath("$.mode").value("OPEN"));
    }

    // ---------------------------------------------------------------- admin

    @Test
    void onlyAdminsManageInvites_notModerators_notUsers_notAnonymous() throws Exception {
        UserAccount mod = staff("MODERATOR");
        UserAccount ana = testData.createUser();
        String body = "{\"maxUses\":1}";
        String any = java.util.UUID.randomUUID().toString();

        for (UserAccount who : new UserAccount[] {mod, ana}) {
            mockMvc.perform(post("/api/admin/invites").with(auth.bearer(who)).contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isForbidden());
            mockMvc.perform(get("/api/admin/invites").with(auth.bearer(who))).andExpect(status().isForbidden());
            mockMvc.perform(post("/api/admin/invites/" + any + "/revoke").with(auth.bearer(who))).andExpect(status().isForbidden());
        }
        mockMvc.perform(get("/api/admin/invites")).andExpect(status().isUnauthorized());
    }

    @Test
    void theCodeIsShownOnce_andNeitherTheListNorTheDatabaseHoldItInPlain() throws Exception {
        JsonNode created = createInvite(3, 30, "grupo de Madrid");
        String code = created.get("code").asText();
        assertThat(code).matches("[23456789A-HJKMNP-Z]{10}");
        assertThat(created.get("id").asText()).matches("[0-9a-f-]{36}");

        String list = mockMvc.perform(get("/api/admin/invites").with(auth.bearer(admin)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(list).doesNotContain(code).doesNotContain("code\"").doesNotContain("Hash").doesNotContain("internalId");
        JsonNode first = objectMapper.readTree(list).get("items").get(0);
        assertThat(first.get("id").asText()).isEqualTo(created.get("id").asText());
        assertThat(first.get("status").asText()).isEqualTo("ACTIVE");
        assertThat(first.get("note").asText()).isEqualTo("grupo de Madrid");
        assertThat(first.get("createdBy").asText()).isEqualTo(admin.getUsername());
        // No numeric id anywhere in an item
        first.fields().forEachRemaining(f -> assertThat(f.getKey()).isNotIn("internalId", "codeHash", "code"));

        List<String> hashes = jdbc.queryForList("SELECT code_hash FROM invite_codes WHERE public_id = ?::uuid", String.class,
                created.get("id").asText());
        assertThat(hashes).hasSize(1);
        assertThat(hashes.get(0)).isNotEqualTo(code).hasSize(64);
    }

    @Test
    void invalidCreationParameters_areRejected() throws Exception {
        for (String body : new String[] {"{\"maxUses\":0}", "{\"maxUses\":100000}", "{\"expiresInDays\":0}"}) {
            mockMvc.perform(post("/api/admin/invites").with(auth.bearer(admin)).contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest());
        }
    }

    @Test
    void theList_isPaginatedWithAnOpaqueCursor_andShowsWhoUsedEachCode() throws Exception {
        JsonNode a = createInvite(2, null, "a");
        createInvite(1, null, "b");
        createInvite(1, null, "c");
        String username = testData.uniqueName("reg");
        register(a.get("code").asText(), username).andExpect(status().isCreated());

        JsonNode page1 = objectMapper.readTree(mockMvc.perform(get("/api/admin/invites?limit=2").with(auth.bearer(admin)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertThat(page1.get("items")).hasSize(2);
        String cursor = page1.get("nextBefore").asText();
        assertThat(cursor).doesNotContain("|").matches("[A-Za-z0-9_-]+");

        JsonNode all = objectMapper.readTree(mockMvc.perform(get("/api/admin/invites?limit=50").with(auth.bearer(admin)))
                .andReturn().getResponse().getContentAsString());
        JsonNode mine = null;
        for (JsonNode item : all.get("items")) {
            if (item.get("id").asText().equals(a.get("id").asText())) {
                mine = item;
            }
        }
        assertThat(mine).isNotNull();
        assertThat(mine.get("usedCount").asInt()).isEqualTo(1);
        assertThat(mine.get("redeemedBy").get(0).get("username").asText()).isEqualTo(username);

        JsonNode page2 = objectMapper.readTree(mockMvc.perform(get("/api/admin/invites?limit=2&before=" + cursor).with(auth.bearer(admin)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        List<String> seen = new ArrayList<>();
        page1.get("items").forEach(i -> seen.add(i.get("id").asText()));
        page2.get("items").forEach(i -> assertThat(seen).doesNotContain(i.get("id").asText()));
        mockMvc.perform(get("/api/admin/invites?before=not-a-cursor").with(auth.bearer(admin))).andExpect(status().isBadRequest());
    }

    @Test
    void createAndRevoke_areAudited_withoutTheCode_andRevokingTwiceIsAConflict() throws Exception {
        JsonNode created = createInvite(1, null, "nota");
        String id = created.get("id").asText();
        mockMvc.perform(post("/api/admin/invites/" + id + "/revoke").with(auth.bearer(admin))).andExpect(status().isNoContent());
        mockMvc.perform(post("/api/admin/invites/" + id + "/revoke").with(auth.bearer(admin))).andExpect(status().isConflict());
        mockMvc.perform(post("/api/admin/invites/" + java.util.UUID.randomUUID() + "/revoke").with(auth.bearer(admin)))
                .andExpect(status().isNotFound());

        List<String> actions = jdbc.queryForList("SELECT action FROM admin_audit_log WHERE target_public_id = ?::uuid ORDER BY id",
                String.class, id);
        assertThat(actions).containsExactly("INVITE_CREATED", "INVITE_REVOKED");
        Integer leaks = jdbc.queryForObject("SELECT count(*) FROM admin_audit_log WHERE note LIKE ?", Integer.class,
                "%" + created.get("code").asText() + "%");
        assertThat(leaks).isZero();
    }

    // ---------------------------------------------------------------- register

    @Test
    void everyKindOfBadCode_getsTheSameNeutralAnswer_andNoAccountIsCreated() throws Exception {
        String expired = createInvite(1, 1, null).get("code").asText();
        jdbc.update("UPDATE invite_codes SET expires_at = now() - interval '1 hour' WHERE code_hash = ?", InviteServiceHash.of(expired));
        JsonNode revokedInvite = createInvite(1, null, null);
        mockMvc.perform(post("/api/admin/invites/" + revokedInvite.get("id").asText() + "/revoke").with(auth.bearer(admin)));
        String exhausted = createInvite(1, null, null).get("code").asText();
        register(exhausted, testData.uniqueName("first")).andExpect(status().isCreated());

        List<String> bad = java.util.Arrays.asList(null, "", "   ", "ABCDEFGHJK", expired, revokedInvite.get("code").asText(), exhausted);
        String reference = null;
        for (String code : bad) {
            String username = testData.uniqueName("nope");
            MvcResult result = register(code, username).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.detail").value(NEUTRAL)).andExpect(jsonPath("$.code").value("INVITE_INVALID")).andReturn();
            JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
            String shape = body.get("detail").asText() + body.get("code").asText() + body.get("status").asText();
            assertThat(reference == null ? reference = shape : reference).isEqualTo(shape);
            assertThat(countUsers(username)).isZero();
        }
    }

    @Test
    void aValidCode_createsTheAccount_countsTheUse_andRecordsWhoEnteredWithIt() throws Exception {
        JsonNode invite = createInvite(2, null, null);
        // Case, spaces and dashes do not matter
        String typed = " " + invite.get("code").asText().toLowerCase().substring(0, 5) + "-" + invite.get("code").asText().substring(5) + " ";
        String username = testData.uniqueName("reg");

        register(typed, username).andExpect(status().isCreated()).andExpect(jsonPath("$.accessToken").exists());

        assertThat(jdbc.queryForObject("SELECT used_count FROM invite_codes WHERE public_id = ?::uuid", Integer.class,
                invite.get("id").asText())).isEqualTo(1);
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM invite_redemptions r JOIN invite_codes c ON c.id = r.invite_id
                JOIN users u ON u.id = r.user_id WHERE c.public_id = ?::uuid AND u.username = ?
                """, Integer.class, invite.get("id").asText(), username)).isEqualTo(1);
    }

    @Test
    void withOneUse_theSecondRegistrationFails() throws Exception {
        String code = createInvite(1, null, null).get("code").asText();
        register(code, testData.uniqueName("one")).andExpect(status().isCreated());
        String second = testData.uniqueName("two");

        register(code, second).andExpect(status().isBadRequest()).andExpect(jsonPath("$.detail").value(NEUTRAL));
        assertThat(countUsers(second)).isZero();
    }

    @Test
    void aFailedRegistration_doesNotConsumeTheCode() throws Exception {
        JsonNode invite = createInvite(1, null, null);
        String code = invite.get("code").asText();
        String taken = testData.createUser().getUsername();

        register(code, taken).andExpect(status().isConflict());
        register(code, testData.uniqueName("short"), "x", "x").andExpect(status().is4xxClientError());

        assertThat(jdbc.queryForObject("SELECT used_count FROM invite_codes WHERE public_id = ?::uuid", Integer.class,
                invite.get("id").asText())).isZero();
        register(code, testData.uniqueName("ok")).andExpect(status().isCreated());
    }

    @Test
    void twoSimultaneousRegistrationsWithTheLastUse_haveExactlyOneWinner() throws Exception {
        String code = createInvite(1, null, null).get("code").asText();
        int n = 6;
        ExecutorService pool = Executors.newFixedThreadPool(n);
        CountDownLatch go = new CountDownLatch(1);
        List<Future<Integer>> results = new ArrayList<>();
        try {
            for (int i = 0; i < n; i++) {
                String username = testData.uniqueName("race");
                results.add(pool.submit(() -> {
                    go.await();
                    return register(code, username).andReturn().getResponse().getStatus();
                }));
            }
            go.countDown();
            int created = 0;
            for (Future<Integer> f : results) {
                int status = f.get();
                assertThat(status).isIn(201, 400);
                if (status == 201) {
                    created++;
                }
            }
            assertThat(created).isEqualTo(1);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void inOpenMode_noCodeIsNeeded_andOneSentAnywayIsNotConsumed() throws Exception {
        registration.setMode(RegistrationMode.OPEN);
        JsonNode invite = createInvite(1, null, null);

        register(null, testData.uniqueName("open")).andExpect(status().isCreated());
        register(invite.get("code").asText(), testData.uniqueName("open")).andExpect(status().isCreated());

        assertThat(jdbc.queryForObject("SELECT used_count FROM invite_codes WHERE public_id = ?::uuid", Integer.class,
                invite.get("id").asText())).isZero();
    }

    @Test
    void existingAccountsStillLogIn_inInviteOnlyMode() throws Exception {
        UserAccount ana = testData.createUser();
        mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json(java.util.Map.of("username", ana.getUsername(), "password", "password123"))))
                .andExpect(status().isOk());
    }

    // ---------------------------------------------------------------- Google

    @Test
    void google_newEmailWithoutCode_isInviteRequired_andNothingIsCreated() {
        String email = testData.uniqueName("g") + "@gmail.test";
        AuthService service = googleAuthService(email);

        assertThatThrownBy(() -> inTx(() -> service.googleLogin("oauth-code", null))).isInstanceOf(InviteRequiredException.class);
        assertThatThrownBy(() -> inTx(() -> service.googleLogin("oauth-code", "  "))).isInstanceOf(InviteRequiredException.class);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM users WHERE lower(email) = ?", Integer.class, email)).isZero();
    }

    @Test
    void google_newEmailWithABadCode_getsTheNeutralError_andNothingIsCreated() {
        String email = testData.uniqueName("g") + "@gmail.test";
        AuthService service = googleAuthService(email);

        assertThatThrownBy(() -> inTx(() -> service.googleLogin("oauth-code", "ABCDEFGHJK"))).isInstanceOf(InvalidInviteException.class);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM users WHERE lower(email) = ?", Integer.class, email)).isZero();
    }

    @Test
    void google_newEmailWithAValidCode_createsTheAccount_andRedeems() throws Exception {
        JsonNode invite = createInvite(1, null, null);
        String email = testData.uniqueName("g") + "@gmail.test";

        inTx(() -> googleAuthService(email).googleLogin("oauth-code", invite.get("code").asText()));

        assertThat(jdbc.queryForObject("SELECT count(*) FROM users WHERE lower(email) = ?", Integer.class, email)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT used_count FROM invite_codes WHERE public_id = ?::uuid", Integer.class,
                invite.get("id").asText())).isEqualTo(1);
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM invite_redemptions r JOIN users u ON u.id = r.user_id WHERE lower(u.email) = ?
                """, Integer.class, email)).isEqualTo(1);
    }

    @Test
    void google_existingEmail_entersWithoutCode_andConsumesNothing() throws Exception {
        UserAccount ana = testData.createUser();
        JsonNode invite = createInvite(1, null, null);

        inTx(() -> googleAuthService(ana.getEmail()).googleLogin("oauth-code", invite.get("code").asText()));
        inTx(() -> googleAuthService(ana.getEmail()).googleLogin("oauth-code", null));

        assertThat(jdbc.queryForObject("SELECT used_count FROM invite_codes WHERE public_id = ?::uuid", Integer.class,
                invite.get("id").asText())).isZero();
    }

    @Test
    void google_twoSimultaneousFirstLoginsOfTheSameEmail_createOneAccount_andBurnOneUse() throws Exception {
        JsonNode invite = createInvite(2, null, null);
        String code = invite.get("code").asText();
        String email = testData.uniqueName("g") + "@gmail.test";
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch go = new CountDownLatch(1);
        try {
            List<Future<Object>> results = new ArrayList<>();
            for (int i = 0; i < 2; i++) {
                results.add(pool.submit(() -> {
                    go.await();
                    return inTx(() -> googleAuthService(email).googleLogin("oauth-code", code));
                }));
            }
            go.countDown();
            for (Future<Object> f : results) {
                assertThat(f.get()).isNotNull(); // neither fails with a 500
            }
        } finally {
            pool.shutdownNow();
        }

        assertThat(jdbc.queryForObject("SELECT count(*) FROM users WHERE lower(email) = ?", Integer.class, email)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT used_count FROM invite_codes WHERE public_id = ?::uuid", Integer.class,
                invite.get("id").asText())).isEqualTo(1);
    }

    @Test
    void google_inOpenMode_needsNoCode() {
        registration.setMode(RegistrationMode.OPEN);
        String email = testData.uniqueName("g") + "@gmail.test";

        inTx(() -> googleAuthService(email).googleLogin("oauth-code", null));

        assertThat(jdbc.queryForObject("SELECT count(*) FROM users WHERE lower(email) = ?", Integer.class, email)).isEqualTo(1);
    }

    @Test
    void google_callsToGoogleRunOutsideAnyTransaction() {
        registration.setMode(RegistrationMode.OPEN);
        String email = testData.uniqueName("g") + "@gmail.test";
        java.util.List<Boolean> activeDuringCalls = new java.util.ArrayList<>();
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
        try {
            authServiceBean.googleLogin("oauth-code", null, null);
        } finally {
            org.springframework.test.util.ReflectionTestUtils.setField(target, "googleAuthService", oldExchange);
            org.springframework.test.util.ReflectionTestUtils.setField(target, "googleTokenVerifier", oldVerifier);
        }

        assertThat(activeDuringCalls).containsExactly(false, false);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM users WHERE lower(email) = ?", Integer.class, email)).isEqualTo(1);
    }

    // ---------------------------------------------------------------- helpers

    /** A real AuthService with Google stubbed (the OAuth exchange needs the network), called inside a transaction like the proxy would. */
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

    private UserAccount staff(String role) {
        UserAccount user = testData.createUser();
        jdbc.update("UPDATE users SET role = ? WHERE id = ?", role, user.getId());
        return user;
    }

    private int countUsers(String username) {
        return jdbc.queryForObject("SELECT count(*) FROM users WHERE username = ?", Integer.class, username);
    }

    private JsonNode createInvite(Integer maxUses, Integer expiresInDays, String note) throws Exception {
        java.util.Map<String, Object> body = new java.util.HashMap<>();
        body.put("maxUses", maxUses);
        body.put("expiresInDays", expiresInDays);
        body.put("note", note);
        return objectMapper.readTree(mockMvc.perform(post("/api/admin/invites").with(auth.bearer(admin))
                .contentType(MediaType.APPLICATION_JSON).content(json(body)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
    }

    private org.springframework.test.web.servlet.ResultActions register(String inviteCode, String username) throws Exception {
        return register(inviteCode, username, "password123", "password123");
    }

    private org.springframework.test.web.servlet.ResultActions register(String inviteCode, String username, String password, String confirm)
            throws Exception {
        return mockMvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON).content(json(
                new RegisterRequest("Nueva Usuaria", username, username + "@test.local", password, confirm, inviteCode))));
    }

    /** The hash is an implementation detail of the service; tests reach it through the same public path the database uses. */
    private static final class InviteServiceHash {
        static String of(String code) {
            try {
                var digest = java.security.MessageDigest.getInstance("SHA-256")
                        .digest(code.toUpperCase().getBytes(java.nio.charset.StandardCharsets.UTF_8));
                return java.util.HexFormat.of().formatHex(digest);
            } catch (java.security.NoSuchAlgorithmException e) {
                throw new IllegalStateException(e);
            }
        }
    }
}
