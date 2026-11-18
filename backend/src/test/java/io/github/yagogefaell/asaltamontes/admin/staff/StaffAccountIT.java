package io.github.yagogefaell.asaltamontes.admin.staff;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.fasterxml.jackson.databind.JsonNode;

import io.github.yagogefaell.asaltamontes.admin.staff.StaffAccountService.Outcome;
import io.github.yagogefaell.asaltamontes.auth.dto.RegisterRequest;
import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.support.StompTestClient;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import io.github.yagogefaell.asaltamontes.user.repository.UserAccountRepository;
import jakarta.servlet.http.Cookie;

/**
 * T45a (D-041): the hidden STAFF administration account. Bootstrap from the variables, allow-list (the panel and
 * nothing else), no WebSocket and invisible to the users. Every test creates its own account with a unique name.
 */
@ExtendWith(OutputCaptureExtension.class)
class StaffAccountIT extends AbstractIntegrationTest {

    private static final String PASSWORD = "a-long-staff-password";

    @LocalServerPort private int port;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private StaffAccountService service;
    @Autowired private StaffAdminProperties properties;
    @Autowired private UserAccountRepository users;

    // ---- bootstrap ----

    @Test
    void firstRunCreatesTheAccount_loginWorks_andTheSecondRunChangesNothing() throws Exception {
        String username = testData.uniqueName("staff");

        assertThat(service.ensure(username, PASSWORD)).isEqualTo(Outcome.CREATED);

        UserAccount staff = users.findByUsernameIgnoreCase(username).orElseThrow();
        assertThat(staff.isStaff()).isTrue();
        assertThat(staff.getRole().name()).isEqualTo("ADMIN");
        assertThat(staff.getIsVerified()).isTrue();
        assertThat(staff.getEmail()).isEqualTo(username.toLowerCase() + "@staff.invalid");
        assertThat(jdbc.queryForObject("SELECT account_type FROM users WHERE id = ?", String.class, staff.getId())).isEqualTo("STAFF");
        login(username, PASSWORD).andExpect(status().isOk()).andExpect(jsonPath("$.accessToken").isNotEmpty());

        String hashBefore = staff.getPassword();
        assertThat(service.ensure(username, PASSWORD)).isEqualTo(Outcome.UNCHANGED);
        assertThat(users.findById(staff.getId()).orElseThrow().getPassword()).isEqualTo(hashBefore);
    }

    @Test
    void changingThePassword_updatesTheHash_andClosesTheOpenSessions() throws Exception {
        String username = testData.uniqueName("staff");
        service.ensure(username, PASSWORD);
        UserAccount staff = users.findByUsernameIgnoreCase(username).orElseThrow();
        Cookie refresh = refreshCookie(login(username, PASSWORD));
        mockMvc.perform(post("/auth/refresh").cookie(refresh)).andExpect(status().isOk());

        assertThat(service.ensure(username, "another-long-staff-password")).isEqualTo(Outcome.PASSWORD_UPDATED);

        mockMvc.perform(post("/auth/refresh").cookie(refresh)).andExpect(status().isUnauthorized());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM refresh_sessions WHERE user_id = ? AND revoked_at IS NULL", Integer.class, staff.getId())).isZero();
        login(username, PASSWORD).andExpect(status().isUnauthorized());
        login(username, "another-long-staff-password").andExpect(status().isOk());
    }

    @Test
    void emptyVariables_doNothing() throws Exception {
        StaffAdminProperties empty = new StaffAdminProperties();
        int before = jdbc.queryForObject("SELECT COUNT(*) FROM users WHERE account_type = 'STAFF'", Integer.class);

        new StaffAccountBootstrap(empty, service).run(new DefaultApplicationArguments());

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM users WHERE account_type = 'STAFF'", Integer.class)).isEqualTo(before);
        // The shared test context runs without the variables, like the Pi
        assertThat(properties.isConfigured()).isFalse();
    }

    @Test
    void aShortPassword_stopsTheStartup_withoutRevealingIt(CapturedOutput output) {
        String username = testData.uniqueName("staff");
        String shortPassword = "only-15-chars-x";

        assertThatThrownBy(() -> service.ensure(username, shortPassword))
                .isInstanceOf(StaffAccountConfigurationException.class)
                .hasMessageContaining("16")
                .hasMessageNotContaining(shortPassword);

        assertThat(users.findByUsernameIgnoreCase(username)).isEmpty();
        assertThat(output.getAll()).doesNotContain(shortPassword);
    }

    @Test
    void anInvalidUsername_orOnlyOneVariable_stopTheStartup() {
        assertThatThrownBy(() -> service.ensure("no spaces allowed", PASSWORD)).isInstanceOf(StaffAccountConfigurationException.class);
        assertThatThrownBy(() -> service.ensure("ab", PASSWORD)).isInstanceOf(StaffAccountConfigurationException.class);
        assertThatThrownBy(() -> new StaffAccountBootstrap(withValues("someone_staff", ""), service).run(new DefaultApplicationArguments()))
                .isInstanceOf(StaffAccountConfigurationException.class).hasMessageContaining("las dos o ninguna");
    }

    @Test
    void aPersonAccountIsNeverTurnedIntoStaff(CapturedOutput output) {
        UserAccount person = testData.createUser();
        String hashBefore = person.getPassword();

        assertThatThrownBy(() -> service.ensure(person.getUsername(), PASSWORD))
                .isInstanceOf(StaffAccountConfigurationException.class)
                .hasMessageContaining("ya es una cuenta de persona")
                .hasMessageNotContaining(PASSWORD);

        UserAccount after = users.findById(person.getId()).orElseThrow();
        assertThat(after.isStaff()).isFalse();
        assertThat(after.getPassword()).isEqualTo(hashBefore);
        assertThat(output.getAll()).doesNotContain(PASSWORD);
    }

    @Test
    void changingTheUsername_suspendsTheOldAccount_andClosesItsSessions() throws Exception {
        String oldName = testData.uniqueName("staff");
        String newName = testData.uniqueName("staff");
        service.ensure(oldName, PASSWORD);
        Cookie oldRefresh = refreshCookie(login(oldName, PASSWORD));

        assertThat(service.ensure(newName, "second-long-staff-password")).isEqualTo(Outcome.CREATED);

        login(oldName, PASSWORD).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/auth/refresh").cookie(oldRefresh)).andExpect(status().isUnauthorized());
        login(newName, "second-long-staff-password").andExpect(status().isOk());
    }

    @Test
    void theStaffAccount_doesNotCountAsTheLastAdminGuard() {
        String username = testData.uniqueName("staff");
        service.ensure(username, PASSWORD);
        Long staffId = users.findByUsernameIgnoreCase(username).orElseThrow().getId();

        assertThat(users.lockActiveAdminIds()).doesNotContain(staffId);
    }

    // ---- allow-list ----

    @Test
    void staffToken_reachesOnlyTheAdminApiAndItsOwnIdentity() throws Exception {
        String token = staffToken();

        mockMvc.perform(get("/api/admin/reports").header(HttpHeaders.AUTHORIZATION, token)).andExpect(status().isOk());
        mockMvc.perform(get("/api/admin/invites").header(HttpHeaders.AUTHORIZATION, token)).andExpect(status().isOk());
        mockMvc.perform(get("/api/admin/verification-requests").header(HttpHeaders.AUTHORIZATION, token)).andExpect(status().isOk());
        mockMvc.perform(get("/api/admin/feedback").header(HttpHeaders.AUTHORIZATION, token)).andExpect(status().isOk());
        mockMvc.perform(get("/api/users/me").header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accountType").value("STAFF"))
                .andExpect(jsonPath("$.fullName").value("Administración"));

        List<MockHttpServletRequestBuilder> forbidden = List.of(
                post("/api/users/follow/someone"),
                get("/api/users/someone"),
                get("/api/users/search").param("query", "a"),
                patch("/api/users/me").contentType(MediaType.APPLICATION_JSON).content("{\"bio\":\"x\"}"),
                get("/api/users/me/export"),
                delete("/api/users/me/deletion"),
                post("/api/users/me/sessions/revoke-all"),
                post("/api/users/me/verification-email"),
                post("/api/users/me/email-change"),
                post("/api/posts").contentType(MediaType.APPLICATION_JSON).content("{}"),
                get("/api/feed"),
                get("/api/conversations"),
                get("/api/events"),
                post("/api/events").contentType(MediaType.APPLICATION_JSON).content("{}"),
                get("/api/communities"),
                post("/api/communities").contentType(MediaType.APPLICATION_JSON).content("{}"),
                get("/api/notifications"),
                get("/api/recommendations/users"),
                post("/api/reports").contentType(MediaType.APPLICATION_JSON).content("{}"),
                post("/api/feedback").contentType(MediaType.APPLICATION_JSON).content("{}"),
                post("/api/media"),
                get("/api/administration"));
        for (MockHttpServletRequestBuilder request : forbidden) {
            mockMvc.perform(request.header(HttpHeaders.AUTHORIZATION, token))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.status").value(403));
        }
        // Not the same method on the allowed path
        mockMvc.perform(post("/api/users/me").header(HttpHeaders.AUTHORIZATION, token)).andExpect(status().isForbidden());
    }

    @Test
    void aPersonWithTheAdminRole_keepsWorkingExactlyAsBefore() throws Exception {
        UserAccount admin = testData.createUser();
        jdbc.update("UPDATE users SET role = 'ADMIN' WHERE id = ?", admin.getId());
        UserAccount other = testData.createUser();

        mockMvc.perform(get("/api/admin/reports").with(auth.bearer(admin))).andExpect(status().isOk());
        mockMvc.perform(get("/api/users/me").with(auth.bearer(admin)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.accountType").value("PERSON"));
        mockMvc.perform(get("/api/users/{u}", other.getUsername()).with(auth.bearer(admin))).andExpect(status().isOk());
        mockMvc.perform(get("/api/conversations").with(auth.bearer(admin))).andExpect(status().isOk());
        mockMvc.perform(get("/api/admin/reports")).andExpect(status().isUnauthorized());
    }

    @Test
    void staffCannotConnectToTheWebSocket() throws Exception {
        String username = testData.uniqueName("staff");
        service.ensure(username, PASSWORD);
        UserAccount staff = users.findByUsernameIgnoreCase(username).orElseThrow();
        StompTestClient stomp = new StompTestClient(port, objectMapper);

        assertThatThrownBy(() -> stomp.connect("Bearer " + auth.loginAs(staff.getUsername())))
                .isInstanceOf(ExecutionException.class);
        // A normal account still connects
        UserAccount ana = testData.createUser();
        stomp.connect("Bearer " + auth.loginAs(ana)).disconnect();
    }

    // ---- invisible ----

    @Test
    void staffAccountIsInvisible_profile404_search_recommendations_andLookupsByName() throws Exception {
        String username = testData.uniqueName("staff");
        service.ensure(username, PASSWORD);
        UserAccount staff = users.findByUsernameIgnoreCase(username).orElseThrow();
        UserAccount me = testData.createUser();
        UserAccount friend = testData.createUser();
        UserAccount visible = testData.createUser();
        follow(me, friend);
        follow(friend, staff);
        follow(friend, visible);

        mockMvc.perform(get("/api/users/{u}", username).with(auth.bearer(me))).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/users/{u}", username.toUpperCase()).with(auth.bearer(me))).andExpect(status().isNotFound());
        mockMvc.perform(post("/api/users/follow/{u}", username).with(auth.bearer(me))).andExpect(status().isNotFound());

        // Search by her name: nothing; by the shared prefix of a real person: the person (control)
        JsonNode search = tree(mockMvc.perform(get("/api/users/search").param("query", username).with(auth.bearer(me)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertThat(search.get("content")).isEmpty();
        JsonNode control = tree(mockMvc.perform(get("/api/users/search").param("query", visible.getUsername()).with(auth.bearer(me)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertThat(control.get("content")).hasSize(1);

        // Recommendations: friend of a friend who follows her; the control account does show up
        JsonNode recommended = tree(mockMvc.perform(get("/api/recommendations/users").param("limit", "50").with(auth.bearer(me)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        List<String> names = recommended.get("items").findValuesAsText("username");
        assertThat(names).contains(visible.getUsername()).doesNotContain(username);
        assertThat(users.findByLowerUsernameIn(List.of(username.toLowerCase()))).isEmpty();
    }

    @Test
    void forgotPasswordForTheStaffMarkerAddress_sendsNothing_andAnswersLikeAnUnknownOne() throws Exception {
        String username = testData.uniqueName("staff");
        service.ensure(username, PASSWORD);
        String email = username.toLowerCase() + "@staff.invalid";

        mockMvc.perform(post("/auth/forgot-password").contentType(MediaType.APPLICATION_JSON).content(json(Map.of("email", email))))
                .andExpect(status().isAccepted());

        assertThat(mail.sentTo(email)).isEmpty();
    }

    @Test
    void nobodyCanRegisterWithTheNonDeliverableStaffDomain() throws Exception {
        String username = testData.uniqueName("newuser");
        RegisterRequest request = new RegisterRequest("Nueva Usuaria", username, username + "@staff.invalid", "password123", "password123");

        mockMvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON).content(json(request)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.errors.email").isNotEmpty());
    }

    // ---- BUG-133: reserved username ----

    @Test
    void theStaffUsernameIsReservedAtRegistration_beforeAndAfterTheAccountExists_andLooksLikeATakenOne() throws Exception {
        String reserved = testData.uniqueName("reserv");
        UserAccount person = testData.createUser(testData.uniqueName("taken"));
        String previous = properties.getAdminUsername();
        properties.setAdminUsername(reserved);
        try {
            // First deployment: the account does not exist yet and the name is already unavailable (any case)
            String takenBody = register(person.getUsername());
            assertThat(users.findByUsernameIgnoreCase(reserved)).isEmpty();
            assertThat(takenBody).contains("\"username\":\"Username ya registrado\"");
            assertThat(withoutVolatileFields(register(reserved))).isEqualTo(withoutVolatileFields(takenBody));
            assertThat(register(reserved.toUpperCase())).contains("\"username\":\"Username ya registrado\"");

            // Once the account exists, nothing changes for the person who tries
            service.ensure(reserved, PASSWORD);
            assertThat(register(reserved)).contains("\"username\":\"Username ya registrado\"");
            assertThat(users.findByUsernameIgnoreCase(reserved).orElseThrow().isStaff()).isTrue();
        } finally {
            properties.setAdminUsername(previous);
        }
    }

    @Test
    void aPersonCannotRenameToTheReservedStaffUsername() throws Exception {
        String reserved = testData.uniqueName("reserv");
        UserAccount me = testData.createUser();
        String previous = properties.getAdminUsername();
        properties.setAdminUsername(reserved);
        try {
            mockMvc.perform(patch("/api/users/me").with(auth.bearer(me)).contentType(MediaType.APPLICATION_JSON)
                            .content(json(Map.of("username", reserved.toUpperCase()))))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.errors.username").value("Username ya registrado"));
        } finally {
            properties.setAdminUsername(previous);
        }
        assertThat(users.findById(me.getId()).orElseThrow().getUsername()).isEqualTo(me.getUsername());
    }

    // ---- helpers ----

    private static String withoutVolatileFields(String body) {
        return body.replaceAll("\"(timestamp|requestId)\":\"[^\"]*\",?", "");
    }

    /** Registers with the given username and returns the body of the 409 (the test fails if it is anything else). */
    private String register(String username) throws Exception {
        RegisterRequest request = new RegisterRequest("Nueva Usuaria", username,
                testData.uniqueName("mail") + "@test.local", "password123", "password123");
        return mockMvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON).content(json(request)))
                .andExpect(status().isConflict()).andReturn().getResponse().getContentAsString();
    }

    private String staffToken() {
        String username = testData.uniqueName("staff");
        service.ensure(username, PASSWORD);
        return "Bearer " + auth.loginAs(username);
    }

    private ResultActions login(String username, String password) throws Exception {
        return mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("username", username, "password", password))));
    }

    private Cookie refreshCookie(ResultActions login) throws Exception {
        return login.andExpect(status().isOk()).andReturn().getResponse().getCookie("refreshToken");
    }

    private JsonNode tree(String body) throws Exception {
        return objectMapper.readTree(body);
    }

    private static StaffAdminProperties withValues(String username, String password) {
        StaffAdminProperties values = new StaffAdminProperties();
        values.setAdminUsername(username);
        values.setAdminPassword(password);
        return values;
    }

    private void follow(UserAccount follower, UserAccount followed) {
        jdbc.update("INSERT INTO user_follow (follower_id, following_id, created_at) VALUES (?, ?, now())",
                follower.getId(), followed.getId());
    }
}
