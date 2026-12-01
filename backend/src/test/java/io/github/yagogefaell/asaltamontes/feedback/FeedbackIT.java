package io.github.yagogefaell.asaltamontes.feedback;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;

import com.fasterxml.jackson.databind.JsonNode;

import io.github.yagogefaell.asaltamontes.infrastructure.ratelimit.RateLimitProperties;
import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.user.deletion.AccountPurgeService;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;

/**
 * T25d: feedback from the testers. Shares the Spring context of the other ITs: the rate limit is switched on the
 * bean inside the test and back off afterwards.
 */
class FeedbackIT extends AbstractIntegrationTest {

    @Autowired private JdbcTemplate jdbc;
    @Autowired private RateLimitProperties rateLimit;
    @Autowired private AccountPurgeService purgeService;
    @LocalServerPort private int port;

    @AfterEach
    void limitOff() {
        rateLimit.setEnabled(false);
    }

    private UserAccount staff(String role) {
        UserAccount user = testData.createUser();
        jdbc.update("UPDATE users SET role = ? WHERE id = ?", role, user.getId());
        return user;
    }

    private String send(UserAccount who, String category, String message, String pageUrl) throws Exception {
        Map<String, Object> body = new java.util.HashMap<>();
        body.put("category", category);
        body.put("message", message);
        body.put("pageUrl", pageUrl);
        return objectMapper.readTree(mockMvc.perform(post("/api/feedback").with(auth.bearer(who))
                .header("User-Agent", "TestAgent/1.0")
                .contentType(MediaType.APPLICATION_JSON).content(json(body)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asText();
    }

    private JsonNode adminList(UserAccount staff, String query) throws Exception {
        return objectMapper.readTree(mockMvc.perform(get("/api/admin/feedback" + query).with(auth.bearer(staff)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }

    @Test
    void feedbackReachesTheAdminList_asPlainText_withoutQueryOrInternalIds() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount mod = staff("MODERATOR");
        String id = send(ana, "BUG", "  <b>no carga</b> el mapa  ", "/events/abc?token=secreto#x");

        JsonNode item = null;
        for (JsonNode n : adminList(mod, "?limit=50").get("items")) {
            if (n.get("id").asText().equals(id)) {
                item = n;
            }
        }
        assertThat(item).isNotNull();
        assertThat(item.get("message").asText()).isEqualTo("<b>no carga</b> el mapa");
        assertThat(item.get("category").asText()).isEqualTo("BUG");
        assertThat(item.get("status").asText()).isEqualTo("NEW");
        assertThat(item.get("pageUrl").asText()).isEqualTo("/events/abc");
        assertThat(item.get("author").asText()).isEqualTo(ana.getUsername());
        assertThat(item.get("userAgent").asText()).isEqualTo("TestAgent/1.0");
        assertThat(item.toString()).doesNotContain("secreto").doesNotContain("\"userId\"");
        // No IP column at all
        assertThat(jdbc.queryForList("SELECT column_name FROM information_schema.columns WHERE table_name = 'feedback'", String.class))
                .noneMatch(c -> c.contains("ip"));
    }

    @Test
    void invalidInput_isRejected_andLongUserAgentIsTruncated() throws Exception {
        UserAccount ana = testData.createUser();
        for (String body : new String[] {
                json(Map.of("category", "BUG", "message", "   ")),
                json(Map.of("category", "BUG", "message", "x".repeat(2001))),
                json(Map.of("category", "NOPE", "message", "hola")),
                json(Map.of("message", "hola"))}) {
            mockMvc.perform(post("/api/feedback").with(auth.bearer(ana)).contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest());
        }
        mockMvc.perform(post("/api/feedback").with(auth.bearer(ana)).header("User-Agent", "u".repeat(900))
                .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("category", "IDEA", "message", "mejor así", "pageUrl", "https://evil.example/x"))))
                .andExpect(status().isCreated());
        Map<String, Object> row = jdbc.queryForMap("SELECT user_agent, page_url FROM feedback WHERE user_id = ?", ana.getId());
        assertThat(((String) row.get("user_agent"))).hasSize(200);
        // An absolute URL is not a page of the app: its path is kept, never a host
        assertThat((String) row.get("page_url")).isEqualTo("/x");
    }

    @Test
    void controlCharacters_neverCauseA500_andPathsWithThemOrDotsAreDropped() throws Exception {
        UserAccount ana = testData.createUser();
        String id = send(ana, "BUG", "hola\u0000 mundo\u0007\nlinea", "/a%00b");
        assertThat(jdbc.queryForObject("SELECT message FROM feedback WHERE public_id = ?::uuid", String.class, id)).isEqualTo("hola mundo\nlinea");
        assertThat(jdbc.queryForObject("SELECT page_url FROM feedback WHERE public_id = ?::uuid", String.class, id)).isNull();
        for (String url : new String[] {"/x/%2e%2e/y", "/x/../y", "/a%0ab", "/a b\u0001"}) {
            String other = send(ana, "BUG", "ok", url);
            assertThat(jdbc.queryForObject("SELECT page_url FROM feedback WHERE public_id = ?::uuid", String.class, other)).isNull();
        }
        // Only control characters: blank after cleaning, a 400
        mockMvc.perform(post("/api/feedback").with(auth.bearer(ana)).contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("category", "BUG", "message", "\u0000\u0000")))).andExpect(status().isBadRequest());
        // A User-Agent with control characters never reaches the service: the Spring Security firewall rejects the header
    }

    @Test
    void dailyLimit_answers429() throws Exception {
        rateLimit.setEnabled(true);
        UserAccount ana = testData.createUser();
        for (int i = 0; i < rateLimit.getFeedbackPerDay(); i++) {
            send(ana, "OTRO", "mensaje " + i, "/");
        }
        mockMvc.perform(post("/api/feedback").with(auth.bearer(ana)).contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("category", "OTRO", "message", "uno más"))))
                .andExpect(status().isTooManyRequests()).andExpect(header().exists("Retry-After"));
        // Another user is not affected
        send(testData.createUser(), "OTRO", "otra usuaria", "/");
    }

    @Test
    void adminEndpoints_areForStaffOnly_andMarkAsSeen() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount mod = staff("MODERATOR");
        UserAccount admin = staff("ADMIN");
        String id = send(ana, "IDEA", "una idea", "/");

        mockMvc.perform(get("/api/admin/feedback").with(auth.bearer(ana))).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/admin/feedback/" + id + "/seen").with(auth.bearer(ana))).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/feedback")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/feedback").contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("category", "BUG", "message", "x")))).andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/admin/feedback/" + id + "/seen").with(auth.bearer(mod))).andExpect(status().isNoContent());
        mockMvc.perform(post("/api/admin/feedback/" + id + "/seen").with(auth.bearer(admin))).andExpect(status().isNoContent());
        mockMvc.perform(post("/api/admin/feedback/" + java.util.UUID.randomUUID() + "/seen").with(auth.bearer(mod)))
                .andExpect(status().isNotFound());

        boolean inNew = false;
        for (JsonNode n : adminList(mod, "?status=NEW&limit=50").get("items")) {
            inNew |= n.get("id").asText().equals(id);
        }
        assertThat(inNew).isFalse();
        boolean inSeen = false;
        for (JsonNode n : adminList(mod, "?status=SEEN&limit=50").get("items")) {
            inSeen |= n.get("id").asText().equals(id);
        }
        assertThat(inSeen).isTrue();
    }

    @Test
    void list_isPaginatedWithOpaqueCursors() throws Exception {
        jdbc.update("DELETE FROM feedback");
        UserAccount ana = testData.createUser();
        UserAccount mod = staff("MODERATOR");
        for (int i = 0; i < 5; i++) {
            send(ana, "OTRO", "m" + i, "/");
        }
        JsonNode first = adminList(mod, "?limit=2");
        assertThat(first.get("items")).hasSize(2);
        assertThat(first.get("items").get(0).get("message").asText()).isEqualTo("m4");
        String cursor = first.get("nextBefore").asText();
        assertThat(cursor).doesNotMatch("\\d+");
        JsonNode second = adminList(mod, "?limit=2&before=" + cursor);
        assertThat(second.get("items").get(0).get("message").asText()).isEqualTo("m2");
        JsonNode third = adminList(mod, "?limit=2&before=" + second.get("nextBefore").asText());
        assertThat(third.get("items")).hasSize(1);
        assertThat(third.get("nextBefore").isNull()).isTrue();
        mockMvc.perform(get("/api/admin/feedback?before=nope").with(auth.bearer(mod))).andExpect(status().isBadRequest());
    }

    @Test
    void export_includesHerFeedback_andNobodyElses() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        send(ana, "BUG", "feedback de ana", "/home");
        send(bea, "BUG", "feedback secreto de bea", "/home");

        HttpResponse<String> response = HttpClient.newHttpClient().send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/users/me/export"))
                        .header("Authorization", "Bearer " + auth.loginAs(ana)).build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).isEqualTo(200);
        JsonNode export = objectMapper.readTree(response.body());
        assertThat(export.get("feedback")).hasSize(1);
        assertThat(export.get("feedback").get(0).get("message").asText()).isEqualTo("feedback de ana");
        assertThat(export.get("feedback").get(0).get("category").asText()).isEqualTo("BUG");
        assertThat(export.toString()).doesNotContain("secreto de bea");
        assertThat(export.get("truncatedSections")).isEmpty();
    }

    @Test
    void accountPurge_deletesHerFeedback_andLeavesTheOthers() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        send(ana, "BUG", "de ana", "/");
        send(bea, "BUG", "de bea", "/");
        jdbc.update("UPDATE users SET deletion_requested_at = now() - interval '15 days' WHERE id = ?", ana.getId());

        // BUG-153: the purge skips a row another transaction holds (SKIP LOCKED), e.g. the last-active day written in the
        // background after her own requests; the job tries again later, the test waits for it
        org.awaitility.Awaitility.await().atMost(java.time.Duration.ofSeconds(10)).until(() -> purgeService.purge(ana.getId()));

        assertThat(jdbc.queryForObject("SELECT count(*) FROM feedback WHERE user_id = ?", Integer.class, ana.getId())).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM feedback WHERE message = 'de ana'", Integer.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM feedback WHERE user_id = ?", Integer.class, bea.getId())).isEqualTo(1);
    }

    @Test
    void theAuthorForeignKey_isSetNullOnDelete() {
        assertThat(jdbc.queryForObject("SELECT count(*) FROM information_schema.referential_constraints WHERE constraint_name = 'fk_feedback_user' AND delete_rule = 'SET NULL'", Integer.class)).isEqualTo(1);
    }
}
