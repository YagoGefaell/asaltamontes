package io.github.yagogefaell.asaltamontes.infrastructure.ratelimit;

import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.net.URI;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import io.github.yagogefaell.asaltamontes.auth.dto.LoginRequest;
import io.github.yagogefaell.asaltamontes.auth.dto.RegisterRequest;
import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.support.TestDataFactory;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;

@TestPropertySource(properties = {
        "asaltamontes.rate-limit.enabled=true",
        "asaltamontes.rate-limit.event-edits-per-hour=2",
        "asaltamontes.rate-limit.groups-created-per-day=2",
        "asaltamontes.rate-limit.group-member-adds-per-hour=2",
        "asaltamontes.rate-limit.chat-write-mode-changes-per-hour=2",
        "asaltamontes.rate-limit.follows-per-hour=3",
        "asaltamontes.rate-limit.event-messages-per-minute=2",
        "asaltamontes.rate-limit.posts-per-day=2",
        "asaltamontes.rate-limit.post-likes-per-hour=3",
        "asaltamontes.rate-limit.post-comments-per-hour=2",
        "asaltamontes.rate-limit.reports-per-day=2",
        "asaltamontes.rate-limit.account-deletion-requests-per-hour=2",
        "asaltamontes.rate-limit.verification-requests-per-day=2",
        "asaltamontes.rate-limit.verify-email-per-minute=3",
        "asaltamontes.rate-limit.ipv6-slash48-factor=4"})
class RateLimitIT extends AbstractIntegrationTest {

    @org.springframework.beans.factory.annotation.Autowired
    private io.github.yagogefaell.asaltamontes.message.service.MessageService messageService;
    @org.springframework.beans.factory.annotation.Autowired
    private io.github.yagogefaell.asaltamontes.event.service.EventService eventService;

    @Test
    void chatWriteModeChanges_areLimitedPerUser_becauseEachOneReachesTheWholeChat() throws Exception {
        UserAccount admin = testData.createUser();
        UserAccount bea = testData.createUser();
        java.util.UUID group = testData.createGroup(admin, bea);
        for (String mode : new String[] {"STAFF", "ALL"}) {
            mockMvc.perform(put("/api/conversations/" + group + "/write-mode").with(auth.bearer(admin))
                    .contentType(MediaType.APPLICATION_JSON).content("{\"writeMode\":\"" + mode + "\"}")).andExpect(status().isOk());
        }
        mockMvc.perform(put("/api/conversations/" + group + "/write-mode").with(auth.bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"writeMode\":\"STAFF\"}"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists(HttpHeaders.RETRY_AFTER));
    }

    @Test
    void communityVerificationRequests_everyAttemptCounts_andGoingOverIs429WithRetryAfter() throws Exception {
        UserAccount owner = testData.createUser();
        var community = testData.createCommunity(owner);
        String path = "/api/communities/" + community.getSlug() + "/verification-request";
        mockMvc.perform(post(path).with(auth.bearer(owner)).contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"club\"}"))
                .andExpect(status().isCreated());
        // Ends in a 409, and still counts
        mockMvc.perform(post(path).with(auth.bearer(owner)).contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"club\"}"))
                .andExpect(status().isConflict());
        mockMvc.perform(post(path).with(auth.bearer(owner)).contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"club\"}"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string(HttpHeaders.RETRY_AFTER, matchesPattern("\\d+")));
    }

    @Test
    void accountDeletionRequests_areLimitedPerUser_andWrongPasswordsCount() throws Exception {
        UserAccount user = testData.createUser();
        for (int i = 0; i < 2; i++) {
            mockMvc.perform(post("/api/users/me/deletion").with(auth.bearer(user)).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"password\":\"wrong-password\"}")).andExpect(status().isForbidden());
        }

        // The right password does not get through either: the password cannot be guessed here
        mockMvc.perform(post("/api/users/me/deletion").with(auth.bearer(user)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"password\":\"" + TestDataFactory.DEFAULT_PASSWORD + "\"}"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string(HttpHeaders.RETRY_AFTER, matchesPattern("\\d+")));
    }

    @Test
    void sixthLoginInAMinuteFromTheSameIp_isRejectedWith429() throws Exception {
        String ip = "10.0.0.1";
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(login(testData.uniqueName("nobody"), "wrong-password").with(from(ip)))
                    .andExpect(status().isUnauthorized());
        }

        mockMvc.perform(login(testData.uniqueName("nobody"), "wrong-password").with(from(ip)))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string(HttpHeaders.RETRY_AFTER, matchesPattern("\\d+")))
                .andExpect(jsonPath("$.title").value("Too Many Requests"));
    }

    @Test
    void loginsRotatingSlash64sInsideOneSlash48_areCappedOnTheSlash48() throws Exception {
        // 5 per /64 and 5 × 4 = 20 per /48 (BUG-178): 20 attempts from 20 /64s pass, the 21st does not
        for (int i = 0; i < 20; i++) {
            mockMvc.perform(login(testData.uniqueName("nobody"), "wrong-password").with(from("2001:db8:178:" + Integer.toHexString(i) + "::1")))
                    .andExpect(status().isUnauthorized());
        }

        mockMvc.perform(login(testData.uniqueName("nobody"), "wrong-password").with(from("2001:db8:178:ff::1")))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string(HttpHeaders.RETRY_AFTER, matchesPattern("\\d+")));
        // A neighbouring /48 keeps its own share
        mockMvc.perform(login(testData.uniqueName("nobody"), "wrong-password").with(from("2001:db8:179:1::1")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void failedLoginsForTheSameUsername_overTheCap_areRejectedEvenFromDifferentIps() throws Exception {
        UserAccount user = testData.createUser();
        // 20 failures (the default cap) from 4 IPs, each one within its own limit of 5
        for (int i = 0; i < 20; i++) {
            mockMvc.perform(login(user.getUsername(), "wrong-password").with(from("10.0.1." + i / 5)))
                    .andExpect(status().isUnauthorized());
        }

        // Even with the right password: the account is locked for the rest of the minute
        mockMvc.perform(login(user.getUsername().toUpperCase(), TestDataFactory.DEFAULT_PASSWORD).with(from("10.0.1.99")))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string(HttpHeaders.RETRY_AFTER, matchesPattern("\\d+")));
    }

    @Test
    void failedLoginsWithANumericUsernameAsAJsonNumber_countAgainstThatUsername() throws Exception {
        // BUG-177: Jackson coerces the number to the String "123..." and the controller logs her in with it
        UserAccount user = testData.createUser(String.valueOf(1_000_000_000L + System.nanoTime() % 1_000_000_000L));
        for (int i = 0; i < 20; i++) {
            mockMvc.perform(numericLogin(user.getUsername(), "wrong-password").with(from("10.0.177." + i / 5)))
                    .andExpect(status().isUnauthorized());
        }

        mockMvc.perform(numericLogin(user.getUsername(), TestDataFactory.DEFAULT_PASSWORD).with(from("10.0.177.99")))
                .andExpect(status().isTooManyRequests());
        mockMvc.perform(login(user.getUsername(), TestDataFactory.DEFAULT_PASSWORD).with(from("10.0.177.98")))
                .andExpect(status().isTooManyRequests());
    }

    private MockHttpServletRequestBuilder numericLogin(String digits, String password) throws Exception {
        return post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":" + digits + ",\"password\":" + json(password) + "}");
    }

    @Test
    void oneIpUsingUpItsLoginsAgainstSomeoneElse_doesNotLockHerOut() throws Exception {
        // BUG-175: the username in the body is chosen by whoever calls
        UserAccount victim = testData.createUser();
        String attacker = "10.0.175.1";
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(login(victim.getUsername(), "wrong-password").with(from(attacker)))
                    .andExpect(status().isUnauthorized());
        }
        mockMvc.perform(login(victim.getUsername(), "wrong-password").with(from(attacker)))
                .andExpect(status().isTooManyRequests());

        mockMvc.perform(login(victim.getUsername(), TestDataFactory.DEFAULT_PASSWORD).with(from("10.0.175.2")))
                .andExpect(status().isOk());
    }

    @Test
    void successfulLogins_doNotCountAgainstTheUsername() throws Exception {
        UserAccount user = testData.createUser();
        for (int i = 0; i < 21; i++) {
            mockMvc.perform(login(user.getUsername(), TestDataFactory.DEFAULT_PASSWORD).with(from("10.0.176." + i / 5)))
                    .andExpect(status().isOk());
        }
    }

    @Test
    void encodedLoginPaths_countAgainstTheSameLimit() throws Exception {
        // BUG-174: MVC decodes /auth/%6cogin and routes it to the login handler
        UserAccount user = testData.createUser();
        mockMvc.perform(login(URI.create("/auth/%6cogin"), user.getUsername(), TestDataFactory.DEFAULT_PASSWORD)
                .with(from("10.0.5.2"))).andExpect(status().isOk());

        String ip = "10.0.5.1";
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(login(URI.create(i % 2 == 0 ? "/auth/%6cogin" : "/auth/log%69n"),
                    testData.uniqueName("nobody"), "wrong-password").with(from(ip)))
                    .andExpect(status().isUnauthorized());
        }

        mockMvc.perform(login(testData.uniqueName("nobody"), "wrong-password").with(from(ip)))
                .andExpect(status().isTooManyRequests());
    }

    @ParameterizedTest
    @ValueSource(strings = {"/auth/%6cogin", "/auth/%6C%6F%67%69%6E", "//auth/login", "/auth//login", "/auth/login/",
            "/auth/login;jsessionid=abc", "/auth;x=y/login", "/auth/LOGIN", "/Auth/Login"})
    void loginPathVariants_areRejectedOnceTheIpIsOverTheLimit(String variant) throws Exception {
        String ip = "10.0.6." + Math.floorMod(variant.hashCode(), 250);
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(login(testData.uniqueName("nobody"), "wrong-password").with(from(ip)))
                    .andExpect(status().isUnauthorized());
        }

        // With a host, so that "//auth/login" is a path and not an authority
        mockMvc.perform(login(URI.create("http://localhost" + variant), testData.uniqueName("nobody"), "wrong-password").with(from(ip)))
                .andExpect(status().isTooManyRequests());
    }

    @Test
    void encodedPathsOfTheOtherAuthEndpoints_areLimitedToo() throws Exception {
        String ip = "10.0.7.1";
        for (int i = 0; i < 3; i++) {
            mockMvc.perform(register().with(from(ip))).andExpect(status().isCreated());
        }
        mockMvc.perform(post(URI.create("/auth/regist%65r")).contentType(MediaType.APPLICATION_JSON).content("{}").with(from(ip)))
                .andExpect(status().isTooManyRequests());

        String other = "10.0.7.2";
        for (int i = 0; i < 3; i++) {
            mockMvc.perform(post(URI.create("/auth/verify-%65mail")).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"token\":\"nope\"}").with(from(other))).andExpect(status().isBadRequest());
        }
        mockMvc.perform(post("/auth/verify-email").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"nope\"}").with(from(other)))
                .andExpect(status().isTooManyRequests());
    }

    @Test
    void fourthVerifyEmailInAMinuteFromTheSameIp_isRejected() throws Exception {
        String ip = "10.0.9.1";
        for (int i = 0; i < 3; i++) {
            mockMvc.perform(post("/auth/verify-email").contentType(MediaType.APPLICATION_JSON)
                    .content("{\"token\":\"nope\"}").with(from(ip))).andExpect(status().isBadRequest());
        }

        mockMvc.perform(post("/auth/verify-email").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"nope\"}").with(from(ip)))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string(HttpHeaders.RETRY_AFTER, matchesPattern("\\d+")));
    }

    @Test
    void secondVerificationResendInAMinute_isRejectedWithRetryAfter() throws Exception {
        UserAccount user = testData.createUser();

        mockMvc.perform(post("/api/users/me/verification-email").with(auth.bearer(user))).andExpect(status().isAccepted());
        mockMvc.perform(post("/api/users/me/verification-email").with(auth.bearer(user)))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string(HttpHeaders.RETRY_AFTER, matchesPattern("\\d+")));
    }

    @Test
    void loginsBelowTheLimit_stillWork() throws Exception {
        UserAccount user = testData.createUser();

        mockMvc.perform(login(user.getUsername(), TestDataFactory.DEFAULT_PASSWORD).with(from("10.0.2.1")))
                .andExpect(status().isOk());
    }

    @Test
    void fourthRegistrationInAMinuteFromTheSameIp_isRejected() throws Exception {
        String ip = "10.0.3.1";
        for (int i = 0; i < 3; i++) {
            mockMvc.perform(register().with(from(ip))).andExpect(status().isCreated());
        }

        mockMvc.perform(register().with(from(ip))).andExpect(status().isTooManyRequests());
    }

    @Test
    void markingNotificationsAsRead_isLimitedPerIp() throws Exception {
        UserAccount user = testData.createUser();
        String ip = "10.0.4.1";
        for (int i = 0; i < 60; i++) {
            mockMvc.perform(post("/api/notifications/read").contentType(MediaType.APPLICATION_JSON).content("{\"all\":true}")
                    .with(auth.bearer(user)).with(from(ip))).andExpect(status().isNoContent());
        }

        mockMvc.perform(post("/api/notifications/read").contentType(MediaType.APPLICATION_JSON).content("{\"all\":true}")
                .with(auth.bearer(user)).with(from(ip))).andExpect(status().isTooManyRequests());
    }

    @Test
    void editingEvents_isLimitedPerUser_withRetryAfter() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        String missing = "/api/events/" + java.util.UUID.randomUUID();
        for (int i = 0; i < 2; i++) {
            mockMvc.perform(patch(missing).with(auth.bearer(ana)).contentType(MediaType.APPLICATION_JSON).content("{}"))
                    .andExpect(status().isNotFound());
        }

        mockMvc.perform(patch(missing).with(auth.bearer(ana)).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string(HttpHeaders.RETRY_AFTER, matchesPattern("\\d+")));
        // Another user is not affected
        mockMvc.perform(patch(missing).with(auth.bearer(bea)).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void creatingGroups_isLimitedPerUser() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        for (int i = 0; i < 2; i++) {
            createGroup(ana, bea).andExpect(status().isOk());
        }

        createGroup(ana, bea).andExpect(status().isTooManyRequests())
                .andExpect(header().string(HttpHeaders.RETRY_AFTER, matchesPattern("\\d+")));
        createGroup(bea, ana).andExpect(status().isOk());
    }

    @Test
    void addingAndExpellingTheSameMember_isLimitedPerUser() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        java.util.UUID group = testData.createGroup(ana, testData.createUser());
        String body = json(java.util.Map.of("usernames", java.util.List.of(bea.getUsername())));
        for (int i = 0; i < 2; i++) {
            mockMvc.perform(post("/api/conversations/" + group + "/participants").with(auth.bearer(ana))
                    .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isOk());
            mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                    .delete("/api/conversations/" + group + "/participants/" + bea.getUsername()).with(auth.bearer(ana)))
                    .andExpect(status().isNoContent());
        }

        mockMvc.perform(post("/api/conversations/" + group + "/participants").with(auth.bearer(ana))
                .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string(HttpHeaders.RETRY_AFTER, matchesPattern("\\d+")));
    }

    @Test
    void following_isLimitedPerUser() throws Exception {
        UserAccount ana = testData.createUser();
        for (int i = 0; i < 3; i++) {
            mockMvc.perform(post("/api/users/follow/{u}", testData.createUser().getUsername()).with(auth.bearer(ana)))
                    .andExpect(status().isOk());
        }

        mockMvc.perform(post("/api/users/follow/{u}", testData.createUser().getUsername()).with(auth.bearer(ana)))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string(HttpHeaders.RETRY_AFTER, matchesPattern("\\d+")));
    }

    @Test
    void writingInAnEventChat_isLimitedPerUser() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        java.util.UUID event = eventService.create(io.github.yagogefaell.asaltamontes.support.TestDataFactory.publishable(new io.github.yagogefaell.asaltamontes.event.dto.CreateEventDto(
                testData.uniqueName("Quedada"), null, io.github.yagogefaell.asaltamontes.event.domain.EventType.MEETUP,
                java.time.Instant.now().plus(3, java.time.temporal.ChronoUnit.DAYS), null, "Europe/Madrid", "Parking", null, null,
                "Vigo", null, null, null, io.github.yagogefaell.asaltamontes.event.domain.EventVisibility.PUBLIC, null)), ana).id();
        mockMvc.perform(post("/api/events/{id}/join", event).with(auth.bearer(bea))).andExpect(status().isOk());
        String body = mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .get("/api/events/{id}/chat", event).with(auth.bearer(ana)))
                .andReturn().getResponse().getContentAsString();
        java.util.UUID chat = java.util.UUID.fromString(objectMapper.readTree(body).get("conversationId").asText());
        messageService.processIncomingMessage(chat, ana.getId(), "uno");
        messageService.processIncomingMessage(chat, ana.getId(), "dos");

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> messageService.processIncomingMessage(chat, ana.getId(), "tres"))
                .isInstanceOf(io.github.yagogefaell.asaltamontes.common.exceptions.TooManyRequestsException.class);
        messageService.processIncomingMessage(chat, bea.getId(), "hola");
    }

    @Test
    void posting_isLimitedPerUser() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        for (int i = 0; i < 2; i++) {
            publish(ana).andExpect(status().isCreated());
        }

        publish(ana).andExpect(status().isTooManyRequests())
                .andExpect(header().string(HttpHeaders.RETRY_AFTER, matchesPattern("\\d+")));
        publish(bea).andExpect(status().isCreated());
    }

    @Test
    void reporting_isLimitedPerUser_andFailedAttemptsCountToo() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        UserAccount cris = testData.createUser();
        // The first two are accepted and rejected (self-report) attempts; both use up the allowance
        report(ana, bea.getUsername()).andExpect(status().isCreated());
        report(ana, ana.getUsername()).andExpect(status().isBadRequest());

        report(ana, cris.getUsername()).andExpect(status().isTooManyRequests())
                .andExpect(header().string(HttpHeaders.RETRY_AFTER, matchesPattern("\\d+")));
        report(bea, cris.getUsername()).andExpect(status().isCreated());
    }

    private org.springframework.test.web.servlet.ResultActions report(UserAccount reporter, String username) throws Exception {
        return mockMvc.perform(post("/api/reports").with(auth.bearer(reporter)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"targetType\":\"USER\",\"target\":\"" + username + "\",\"reason\":\"SPAM\"}"));
    }

    @Test
    void likingAndCommenting_areLimitedPerUser() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        String id = objectMapper.readTree(publish(ana).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString())
                .get("id").asText();

        // Likes and unlikes share the limit, and a repeated (no-op) like counts too
        for (int i = 0; i < 3; i++) {
            mockMvc.perform(put("/api/posts/" + id + "/like").with(auth.bearer(bea))).andExpect(status().isOk());
        }
        mockMvc.perform(delete("/api/posts/" + id + "/like").with(auth.bearer(bea))).andExpect(status().isTooManyRequests())
                .andExpect(header().string(HttpHeaders.RETRY_AFTER, matchesPattern("\\d+")));
        mockMvc.perform(put("/api/posts/" + id + "/like").with(auth.bearer(ana))).andExpect(status().isOk());

        for (int i = 0; i < 2; i++) {
            mockMvc.perform(post("/api/posts/" + id + "/comments").with(auth.bearer(bea)).contentType(MediaType.APPLICATION_JSON)
                    .content(json(java.util.Map.of("body", "hola")))).andExpect(status().isCreated());
        }
        mockMvc.perform(post("/api/posts/" + id + "/comments").with(auth.bearer(bea)).contentType(MediaType.APPLICATION_JSON)
                .content(json(java.util.Map.of("body", "hola")))).andExpect(status().isTooManyRequests())
                .andExpect(header().string(HttpHeaders.RETRY_AFTER, matchesPattern("\\d+")));
        mockMvc.perform(post("/api/posts/" + id + "/comments").with(auth.bearer(ana)).contentType(MediaType.APPLICATION_JSON)
                .content(json(java.util.Map.of("body", "hola")))).andExpect(status().isCreated());
    }

    private org.springframework.test.web.servlet.ResultActions publish(UserAccount by) throws Exception {
        return mockMvc.perform(post("/api/posts").with(auth.bearer(by)).contentType(MediaType.APPLICATION_JSON)
                .content(json(java.util.Map.of("body", "hola"))));
    }

    private org.springframework.test.web.servlet.ResultActions createGroup(UserAccount by, UserAccount member) throws Exception {
        return mockMvc.perform(post("/api/conversations/group").with(auth.bearer(by)).contentType(MediaType.APPLICATION_JSON)
                .content(json(java.util.Map.of("groupName", "g", "users", java.util.List.of(member.getUsername())))));
    }

    private MockHttpServletRequestBuilder login(String username, String password) throws Exception {
        return login(URI.create("/auth/login"), username, password);
    }

    private MockHttpServletRequestBuilder login(URI path, String username, String password) throws Exception {
        return post(path).contentType(MediaType.APPLICATION_JSON).content(json(new LoginRequest(username, password)));
    }

    private MockHttpServletRequestBuilder register() throws Exception {
        String username = testData.uniqueName("reg");
        return post("/auth/register").contentType(MediaType.APPLICATION_JSON).content(json(
                new RegisterRequest("Nueva Usuaria", username, username + "@test.local", "password123", "password123")));
    }

    private static RequestPostProcessor from(String ip) {
        return request -> {
            request.setRemoteAddr(ip);
            return request;
        };
    }
}
