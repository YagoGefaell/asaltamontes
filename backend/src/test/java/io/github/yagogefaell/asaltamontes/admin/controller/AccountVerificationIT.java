package io.github.yagogefaell.asaltamontes.admin.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;

import com.fasterxml.jackson.databind.JsonNode;

import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import io.github.yagogefaell.asaltamontes.user.repository.UserAccountRepository;

/**
 * T77 (D-070, D-077): the ✓ of a verified account. Only an ADMIN gives or takes it, every change is audited, an account
 * cannot set it on itself, and the public DTOs that show a user carry it as {@code verified}.
 */
class AccountVerificationIT extends AbstractIntegrationTest {

    @Autowired private JdbcTemplate jdbc;
    @Autowired private UserAccountRepository users;

    private UserAccount withRole(String role) {
        UserAccount user = testData.createUser();
        jdbc.update("UPDATE users SET role = ? WHERE id = ?", role, user.getId());
        return user;
    }

    private boolean isVerified(UserAccount user) {
        return Boolean.TRUE.equals(jdbc.queryForObject("SELECT verified_at IS NOT NULL FROM users WHERE id = ?", Boolean.class, user.getId()));
    }

    private long audits(String action, UserAccount actor, UserAccount target) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM admin_audit_log WHERE action = ? AND actor_id = ? AND target_user_id = ?",
                Long.class, action, actor.getId(), target.getId());
    }

    private JsonNode body(org.springframework.test.web.servlet.ResultActions result) throws Exception {
        return objectMapper.readTree(result.andReturn().getResponse().getContentAsString());
    }

    @Test
    void onlyAnAdmin_canVerify_andUnverify() throws Exception {
        UserAccount target = testData.createUser();
        for (String action : List.of("verify", "unverify")) {
            String url = "/api/admin/users/" + target.getUsername() + "/" + action;
            mockMvc.perform(post(url)).andExpect(status().isUnauthorized());
            mockMvc.perform(post(url).with(auth.bearer(testData.createUser()))).andExpect(status().isForbidden());
            mockMvc.perform(post(url).with(auth.bearer(withRole("MODERATOR")))).andExpect(status().isForbidden());
            // Not even on herself
            mockMvc.perform(post(url).with(auth.bearer(target))).andExpect(status().isForbidden());
        }
        assertThat(isVerified(target)).isFalse();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM admin_audit_log WHERE target_user_id = ? AND action IN ('USER_VERIFIED', 'USER_UNVERIFIED')",
                Long.class, target.getId())).isZero();
    }

    @Test
    void verifyAndUnverify_areAudited_andAnswer409WhenNothingChanges() throws Exception {
        UserAccount admin = withRole("ADMIN");
        UserAccount target = testData.createUser();
        String base = "/api/admin/users/" + target.getUsername().toUpperCase();

        mockMvc.perform(post(base + "/verify").with(auth.bearer(admin))).andExpect(status().isNoContent());
        assertThat(isVerified(target)).isTrue();
        assertThat(audits("USER_VERIFIED", admin, target)).isEqualTo(1);
        mockMvc.perform(post(base + "/verify").with(auth.bearer(admin))).andExpect(status().isConflict());
        assertThat(audits("USER_VERIFIED", admin, target)).isEqualTo(1);

        // The detail of the panel says so
        mockMvc.perform(get("/api/admin/users/" + target.getUsername()).with(auth.bearer(admin)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.verified").value(true));

        mockMvc.perform(post(base + "/unverify").with(auth.bearer(admin))).andExpect(status().isNoContent());
        assertThat(isVerified(target)).isFalse();
        assertThat(audits("USER_UNVERIFIED", admin, target)).isEqualTo(1);
        mockMvc.perform(post(base + "/unverify").with(auth.bearer(admin))).andExpect(status().isConflict());
        assertThat(audits("USER_UNVERIFIED", admin, target)).isEqualTo(1);
    }

    @Test
    void theStaffAccount_purgedOnes_andUnknownOnes_areNotFound() throws Exception {
        UserAccount admin = withRole("ADMIN");
        UserAccount staff = testData.createUser();
        jdbc.update("UPDATE users SET role = 'ADMIN', account_type = 'STAFF' WHERE id = ?", staff.getId());
        UserAccount purged = testData.createUser();
        jdbc.update("UPDATE users SET deleted_at = now() WHERE id = ?", purged.getId());

        for (String username : List.of(staff.getUsername(), purged.getUsername(), "nadiexyz")) {
            mockMvc.perform(post("/api/admin/users/" + username + "/verify").with(auth.bearer(admin))).andExpect(status().isNotFound());
        }
        assertThat(isVerified(staff)).isFalse();
        assertThat(isVerified(purged)).isFalse();

        // Pending deletion: no seal (409), but one she had can still be taken away
        UserAccount leaving = testData.createUser();
        jdbc.update("UPDATE users SET deletion_requested_at = now() WHERE id = ?", leaving.getId());
        mockMvc.perform(post("/api/admin/users/" + leaving.getUsername() + "/verify").with(auth.bearer(admin))).andExpect(status().isConflict());
        assertThat(isVerified(leaving)).isFalse();
        jdbc.update("UPDATE users SET verified_at = now() WHERE id = ?", leaving.getId());
        mockMvc.perform(post("/api/admin/users/" + leaving.getUsername() + "/unverify").with(auth.bearer(admin))).andExpect(status().isNoContent());
    }

    @Test
    void anAccount_cannotSetIt_byEditingHerProfile_andAnEntitySaveNeverClearsIt() throws Exception {
        UserAccount ana = testData.createUser();
        mockMvc.perform(patch("/api/users/me").with(auth.bearer(ana)).contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("bio", "hola", "verified", true, "verifiedAt", "2026-01-01T00:00:00"))))
                .andExpect(status().isOk());
        assertThat(isVerified(ana)).isFalse();

        // Verified by an admin, then a save of a stale copy of the entity (any profile update) does not take it away
        UserAccount stale = users.findById(ana.getId()).orElseThrow();
        mockMvc.perform(post("/api/admin/users/" + ana.getUsername() + "/verify").with(auth.bearer(withRole("ADMIN"))))
                .andExpect(status().isNoContent());
        stale.setUpdatedAt(java.time.LocalDateTime.now());
        users.saveAndFlush(stale);
        assertThat(isVerified(ana)).isTrue();
    }

    @Test
    void publicDtos_carryTheSeal_forAVerifiedAccount_andFalseForTheOthers() throws Exception {
        UserAccount official = testData.createUser();
        UserAccount other = testData.createUser();
        UserAccount viewer = testData.createUser();
        jdbc.update("UPDATE users SET verified_at = now() WHERE id = ?", official.getId());

        // Profile
        mockMvc.perform(get("/api/users/" + official.getUsername()).with(auth.bearer(viewer)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.verified").value(true));
        mockMvc.perform(get("/api/users/" + other.getUsername()).with(auth.bearer(viewer)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.verified").value(false));
        // Her own profile
        mockMvc.perform(get("/api/users/me").with(auth.bearer(official)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.verified").value(true));

        // Search
        JsonNode found = body(mockMvc.perform(get("/api/users/search").param("query", official.getUsername()).with(auth.bearer(viewer)))
                .andExpect(status().isOk()));
        assertThat(rowOf(found.get("content"), official.getUsername()).get("verified").asBoolean()).isTrue();
        JsonNode foundOther = body(mockMvc.perform(get("/api/users/search").param("query", other.getUsername()).with(auth.bearer(viewer)))
                .andExpect(status().isOk()));
        assertThat(rowOf(foundOther.get("content"), other.getUsername()).get("verified").asBoolean()).isFalse();

        // Followers and following lists
        mockMvc.perform(post("/api/users/follow/" + official.getUsername()).with(auth.bearer(viewer))).andExpect(status().is2xxSuccessful());
        JsonNode following = body(mockMvc.perform(get("/api/users/following/" + viewer.getUsername()).with(auth.bearer(viewer)))
                .andExpect(status().isOk()));
        assertThat(rowOf(following.get("content"), official.getUsername()).get("verified").asBoolean()).isTrue();
        JsonNode followers = body(mockMvc.perform(get("/api/users/followers/" + official.getUsername()).with(auth.bearer(other)))
                .andExpect(status().isOk()));
        assertThat(rowOf(followers.get("content"), viewer.getUsername()).get("verified").asBoolean()).isFalse();

        // Post and comment on her profile
        String postId = body(mockMvc.perform(post("/api/posts").with(auth.bearer(official)).contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("body", "Salida del domingo")))).andExpect(status().isCreated())).get("id").asText();
        mockMvc.perform(get("/api/posts/" + postId).with(auth.bearer(viewer)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.author.verified").value(true));
        mockMvc.perform(post("/api/posts/" + postId + "/comments").with(auth.bearer(official)).contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("body", "¡Os esperamos!")))).andExpect(status().isCreated())
                .andExpect(jsonPath("$.author.verified").value(true));
        mockMvc.perform(post("/api/posts/" + postId + "/comments").with(auth.bearer(viewer)).contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("body", "Allí estaré")))).andExpect(status().isCreated())
                .andExpect(jsonPath("$.author.verified").value(false));
        JsonNode comments = body(mockMvc.perform(get("/api/posts/" + postId + "/comments").with(auth.bearer(viewer))).andExpect(status().isOk()));
        assertThat(comments.get("items").get(0).get("author").get("verified").asBoolean()).isTrue();
        assertThat(comments.get("items").get(1).get("author").get("verified").asBoolean()).isFalse();

        // Event she organizes: detail and listing
        Map<String, Object> event = new LinkedHashMap<>();
        event.put("title", testData.uniqueName("Quedada"));
        event.put("type", "MEETUP");
        event.put("timezone", "Europe/Madrid");
        event.put("startsAt", Instant.now().plus(7, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS).toString());
        event.put("meetingPointName", "Castrelos");
        String eventId = body(mockMvc.perform(post("/api/events").with(auth.bearer(official)).contentType(MediaType.APPLICATION_JSON)
                .content(json(io.github.yagogefaell.asaltamontes.support.TestDataFactory.publishable(event)))).andExpect(status().isCreated())).get("id").asText();
        mockMvc.perform(get("/api/events/" + eventId).with(auth.bearer(viewer)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.organizerVerified").value(true));
        JsonNode listed = body(mockMvc.perform(get("/api/users/" + official.getUsername() + "/events").with(auth.bearer(viewer)))
                .andExpect(status().isOk()));
        JsonNode items = listed.has("items") ? listed.get("items") : listed.get("content");
        assertThat(items.get(0).get("organizerVerified").asBoolean()).isTrue();
    }

    private static JsonNode rowOf(JsonNode rows, String username) {
        for (JsonNode row : rows) {
            if (row.get("username").asText().equals(username)) {
                return row;
            }
        }
        throw new AssertionError("No row for " + username + " in " + rows);
    }
}
