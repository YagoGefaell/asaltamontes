package io.github.yagogefaell.asaltamontes.admin.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.lang.reflect.RecordComponent;
import java.sql.Date;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import com.fasterxml.jackson.databind.JsonNode;

import io.github.yagogefaell.asaltamontes.admin.dto.AdminUserDetailDto;
import io.github.yagogefaell.asaltamontes.admin.dto.AdminUserSummaryDto;
import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;

/**
 * T46b: user list and detail for the administration panel. The database is shared with the other tests, so every
 * list is filtered by a prefix that is unique to the test (BUG-131) instead of looking in the global listing.
 */
class AdminUserDirectoryIT extends AbstractIntegrationTest {

    @Autowired private JdbcTemplate jdbc;

    private String prefix() {
        return "zq" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
    }

    private UserAccount withRole(String role) {
        UserAccount user = testData.createUser();
        jdbc.update("UPDATE users SET role = ? WHERE id = ?", role, user.getId());
        return user;
    }

    private UserAccount admin() {
        return withRole("ADMIN");
    }

    private UserAccount staffAccount(String username) {
        UserAccount user = testData.createUser(username);
        jdbc.update("UPDATE users SET role = 'ADMIN', account_type = 'STAFF' WHERE id = ?", user.getId());
        return user;
    }

    private JsonNode list(UserAccount actor, String query) throws Exception {
        String body = search(actor, query).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body);
    }

    /** D-044: the search goes in a POST body. {@code query} is written like a query string ("?q=a&status=B") for readability; values are taken as they are. */
    private org.springframework.test.web.servlet.ResultActions search(UserAccount actor, String query) throws Exception {
        java.util.Map<String, String> body = new java.util.HashMap<>();
        for (String pair : query.replaceFirst("^\\?", "").split("&")) {
            if (pair.isEmpty()) continue;
            int eq = pair.indexOf('=');
            body.put(pair.substring(0, eq), pair.substring(eq + 1)); // raw: the tests pass literal % and _
        }
        return mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/admin/users/search")
                .with(auth.bearer(actor)).contentType(org.springframework.http.MediaType.APPLICATION_JSON).content(json(body)));
    }

    private Set<String> usernames(JsonNode page) {
        Set<String> names = new HashSet<>();
        page.get("items").forEach(i -> names.add(i.get("username").asText()));
        return names;
    }

    private long auditCount(UserAccount actor, UserAccount target) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM admin_audit_log WHERE action = 'ADMIN_VIEW_USER' AND actor_id = ? AND target_user_id = ?",
                Long.class, actor.getId(), target.getId());
    }

    @Test
    void onlyAdmins_andTheStaffAccount_canUseIt() throws Exception {
        UserAccount target = testData.createUser();
        for (String url : List.of("/api/admin/users", "/api/admin/users/" + target.getUsername())) {
            mockMvc.perform(get(url)).andExpect(status().isUnauthorized());
            mockMvc.perform(get(url).with(auth.bearer(testData.createUser()))).andExpect(status().isForbidden());
            mockMvc.perform(get(url).with(auth.bearer(withRole("MODERATOR")))).andExpect(status().isForbidden());
            mockMvc.perform(get(url).with(auth.bearer(admin()))).andExpect(status().isOk());
            mockMvc.perform(get(url).with(auth.bearer(staffAccount(prefix())))).andExpect(status().isOk());
        }
    }

    @Test
    void list_filtersByStatus_excludesStaffAndPurged_andNeverHasTheEmail() throws Exception {
        String p = prefix();
        UserAccount actor = admin();
        UserAccount active = testData.createUser(p + "act");
        UserAccount suspended = testData.createUser(p + "sus");
        jdbc.update("UPDATE users SET suspended_permanently = true WHERE id = ?", suspended.getId());
        UserAccount tempSuspended = testData.createUser(p + "tmp");
        jdbc.update("UPDATE users SET suspended_until = now() + interval '1 day' WHERE id = ?", tempSuspended.getId());
        UserAccount suspensionOver = testData.createUser(p + "end");
        jdbc.update("UPDATE users SET suspended_until = now() - interval '1 day' WHERE id = ?", suspensionOver.getId());
        UserAccount pending = testData.createUser(p + "pen");
        jdbc.update("UPDATE users SET deletion_requested_at = now(), suspended_permanently = true WHERE id = ?", pending.getId());
        UserAccount purged = testData.createUser(p + "del");
        jdbc.update("UPDATE users SET deleted_at = now() WHERE id = ?", purged.getId());
        staffAccount(p + "stf");

        JsonNode all = list(actor, "?q=" + p);
        assertThat(usernames(all)).containsExactlyInAnyOrder(active.getUsername(), suspended.getUsername(),
                tempSuspended.getUsername(), suspensionOver.getUsername(), pending.getUsername());
        assertThat(usernames(list(actor, "?q=" + p + "&status=ACTIVE"))).containsExactlyInAnyOrder(active.getUsername(), suspensionOver.getUsername());
        assertThat(usernames(list(actor, "?q=" + p + "&status=SUSPENDED"))).containsExactlyInAnyOrder(suspended.getUsername(), tempSuspended.getUsername());
        assertThat(usernames(list(actor, "?q=" + p + "&status=PENDING_DELETION"))).containsExactly(pending.getUsername());
        mockMvc.perform(get("/api/admin/users?status=BOGUS").with(auth.bearer(actor))).andExpect(status().isBadRequest());

        // Nothing resembling an email, in any field of any row
        String raw = search(actor, "?q=" + p).andReturn().getResponse().getContentAsString();
        assertThat(raw).doesNotContain("email").doesNotContain("@test.local");
    }

    @Test
    void list_rowHasTheDocumentedFields() throws Exception {
        String p = prefix();
        UserAccount ana = testData.createUser(p + "ana");
        jdbc.update("UPDATE users SET last_active_on = ?, role = 'MODERATOR' WHERE id = ?", Date.valueOf(LocalDate.now().minusDays(2)), ana.getId());
        testData.createCommunity(ana);
        testData.createCommunity(ana);
        jdbc.update("INSERT INTO events (public_id, title, type, status, starts_at, timezone, attendee_count, visibility, organizer_id, created_at) "
                + "VALUES (?, 'Quedada', 'MEETUP', 'SCHEDULED', now(), 'Europe/Madrid', 1, 'PUBLIC', ?, now())", UUID.randomUUID(), ana.getId());

        JsonNode row = list(admin(), "?q=" + p).get("items").get(0);
        assertThat(row.get("username").asText()).isEqualTo(ana.getUsername());
        assertThat(row.get("role").asText()).isEqualTo("MODERATOR");
        assertThat(row.get("status").asText()).isEqualTo("ACTIVE");
        assertThat(row.get("lastActiveOn").asText()).isEqualTo(LocalDate.now().minusDays(2).toString());
        assertThat(row.get("communities").asInt()).isEqualTo(2);
        assertThat(row.get("eventsOrganized").asInt()).isEqualTo(1);
        assertThat(row.get("createdAt").asText()).isNotBlank();
        assertThat(row.get("fullName").asText()).isNotBlank();
    }

    @Test
    void list_isPaginatedByAnOpaqueCursor_twentyPerPage_newestFirst() throws Exception {
        String p = prefix();
        UserAccount actor = admin();
        List<String> expected = new ArrayList<>();
        for (int i = 0; i < 25; i++) {
            UserAccount u = testData.createUser(p + String.format("%02d", i));
            jdbc.update("UPDATE users SET created_at = now() - (? * interval '1 minute') WHERE id = ?", i, u.getId());
            expected.add(u.getUsername());
        }
        // Two created at exactly the same instant: the tie must not lose or repeat anyone
        jdbc.update("UPDATE users SET created_at = (SELECT created_at FROM users WHERE username = ?) WHERE username = ?",
                expected.get(4), expected.get(5));

        JsonNode first = list(actor, "?q=" + p);
        assertThat(first.get("items")).hasSize(20);
        String cursor = first.get("nextBefore").asText();
        // Opaque: it carries no internal id and is not a plain number
        assertThat(cursor).doesNotContainPattern("^\\d+$");
        JsonNode second = list(actor, "?q=" + p + "&cursor=" + cursor);
        assertThat(second.get("items")).hasSize(5);
        assertThat(second.get("nextBefore").isNull()).isTrue();

        List<String> seen = new ArrayList<>();
        first.get("items").forEach(i -> seen.add(i.get("username").asText()));
        second.get("items").forEach(i -> seen.add(i.get("username").asText()));
        assertThat(seen).hasSize(25).doesNotHaveDuplicates().containsExactlyInAnyOrderElementsOf(expected);
        // Newest first: i = 0 is the newest
        assertThat(seen.get(0)).isEqualTo(expected.get(0));
        assertThat(seen.get(24)).isEqualTo(expected.get(24));

        for (String bad : List.of("abc", "!!!", "dXxhfDF8", java.util.Base64.getUrlEncoder().withoutPadding().encodeToString("u|x|y".getBytes()))) {
            search(actor, "?q=" + p + "&cursor=" + bad).andExpect(status().isBadRequest());
        }
    }

    @Test
    void search_isAPrefixOfUsernameOrFullName_caseInsensitive_andWildcardsAreLiteral() throws Exception {
        String p = prefix();
        UserAccount actor = admin();
        UserAccount byName = testData.createUser("u" + p + "x");
        jdbc.update("UPDATE user_profiles SET full_name = ? WHERE user_id = ?", "Zorzal " + p, byName.getId());
        UserAccount byUsername = testData.createUser(p + "yy");

        assertThat(usernames(list(actor, "?q=" + p.toUpperCase()))).containsExactly(byUsername.getUsername());
        assertThat(usernames(list(actor, "?q=Zorzal " + p))).containsExactly(byName.getUsername());
        assertThat(usernames(list(actor, "?q=zorzal"))).contains(byName.getUsername());
        // Prefix, not substring
        assertThat(usernames(list(actor, "?q=" + p.substring(2)))).isEmpty();
        // % and _ do not act as wildcards
        assertThat(usernames(list(actor, "?q=" + p + "%"))).isEmpty();
        assertThat(usernames(list(actor, "?q=" + p.substring(0, 5) + "_"))).isEmpty();
        search(actor, "?q=" + "a".repeat(51)).andExpect(status().isBadRequest());
    }

    @Test
    void theSearchTextNeverGoesInTheQueryString() throws Exception {
        String p = prefix();
        UserAccount actor = admin();
        UserAccount hit = testData.createUser(p + "_x");

        // A q in the URL is ignored: the GET only lists, so nothing typed ends up in an access log (D-044)
        JsonNode unfiltered = objectMapper.readTree(mockMvc.perform(get("/api/admin/users?q=" + p).with(auth.bearer(actor)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertThat(unfiltered.get("items").size()).isGreaterThan(0);
        assertThat(usernames(list(actor, "?q=" + p))).containsExactly(hit.getUsername());
        search(testData.createUser(), "?q=" + p).andExpect(status().isForbidden());
    }

    @Test
    void detail_hasTheEmail_andEveryReadIsAudited() throws Exception {
        UserAccount actor = admin();
        UserAccount target = testData.createUser();
        UserAccount other = testData.createUser();
        jdbc.update("UPDATE user_profiles SET followers_count = 3, following_count = 4 WHERE user_id = ?", target.getId());
        jdbc.update("INSERT INTO reports (public_id, reporter_id, reported_user_id, target_type, target_id, reason) VALUES (?, ?, ?, 'USER', ?, 'SPAM')",
                UUID.randomUUID(), other.getId(), target.getId(), target.getId());
        jdbc.update("INSERT INTO reports (public_id, reporter_id, reported_user_id, target_type, target_id, reason, status) VALUES (?, ?, ?, 'USER', ?, 'SPAM', 'DISMISSED')",
                UUID.randomUUID(), other.getId(), target.getId(), target.getId());
        jdbc.update("INSERT INTO admin_audit_log (public_id, actor_id, action, target_user_id, note, created_at) VALUES (?, ?, 'USER_SUSPENDED', ?, '7 days: spam', now() - interval '2 hours')",
                UUID.randomUUID(), actor.getId(), target.getId());
        jdbc.update("INSERT INTO admin_audit_log (public_id, actor_id, action, target_user_id, created_at) VALUES (?, ?, 'USER_UNSUSPENDED', ?, now() - interval '1 hour')",
                UUID.randomUUID(), actor.getId(), target.getId());
        jdbc.update("INSERT INTO admin_audit_log (public_id, actor_id, action, target_user_id) VALUES (?, ?, 'REPORT_DISMISSED', ?)",
                UUID.randomUUID(), actor.getId(), target.getId());
        assertThat(auditCount(actor, target)).isZero();

        String raw = mockMvc.perform(get("/api/admin/users/" + target.getUsername().toUpperCase()).with(auth.bearer(actor)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value(target.getUsername()))
                .andExpect(jsonPath("$.email").value(target.getEmail()))
                .andExpect(jsonPath("$.emailVerified").isBoolean())
                .andExpect(jsonPath("$.signInMethod").value("PASSWORD"))
                .andExpect(jsonPath("$.followers").value(3))
                .andExpect(jsonPath("$.following").value(4))
                .andExpect(jsonPath("$.reports.total").value(2))
                .andExpect(jsonPath("$.reports.open").value(1))
                .andExpect(jsonPath("$.suspensions.length()").value(2))
                .andExpect(jsonPath("$.suspensions[0].action").value("USER_UNSUSPENDED"))
                .andExpect(jsonPath("$.suspensions[1].action").value("USER_SUSPENDED"))
                .andExpect(jsonPath("$.suspensions[1].note").value("7 days: spam"))
                .andReturn().getResponse().getContentAsString();
        assertThat(raw).doesNotContain("passwordHash").doesNotContain("password_hash").doesNotContain("birth")
                .doesNotContain("phone").doesNotContain("city").doesNotContain(target.getPassword());
        assertThat(auditCount(actor, target)).isEqualTo(1);

        mockMvc.perform(get("/api/admin/users/" + target.getUsername()).with(auth.bearer(actor))).andExpect(status().isOk());
        assertThat(auditCount(actor, target)).isEqualTo(2);
        // The audit entry holds the actor and the target and nothing else
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM admin_audit_log WHERE action = 'ADMIN_VIEW_USER' AND target_user_id = ? "
                + "AND (note IS NOT NULL OR report_id IS NOT NULL OR target_public_id IS NOT NULL)", Long.class, target.getId())).isZero();
    }

    @Test
    void detail_ofAnAccountWithoutPassword_isGoogle() throws Exception {
        UserAccount target = testData.createUser();
        jdbc.update("UPDATE users SET password_hash = NULL WHERE id = ?", target.getId());
        mockMvc.perform(get("/api/admin/users/" + target.getUsername()).with(auth.bearer(admin())))
                .andExpect(status().isOk()).andExpect(jsonPath("$.signInMethod").value("GOOGLE"));
    }

    @Test
    void detail_ofStaffPurgedOrUnknown_is404_andNotAudited() throws Exception {
        UserAccount actor = admin();
        UserAccount staff = staffAccount(prefix());
        UserAccount purged = testData.createUser();
        jdbc.update("UPDATE users SET deleted_at = now() WHERE id = ?", purged.getId());
        for (UserAccount target : List.of(staff, purged)) {
            mockMvc.perform(get("/api/admin/users/" + target.getUsername()).with(auth.bearer(actor))).andExpect(status().isNotFound());
            assertThat(auditCount(actor, target)).isZero();
        }
        mockMvc.perform(get("/api/admin/users/" + prefix()).with(auth.bearer(actor))).andExpect(status().isNotFound());
        // A moderator is refused before anything is read, so nothing is audited either
        UserAccount moderator = withRole("MODERATOR");
        UserAccount target = testData.createUser();
        mockMvc.perform(get("/api/admin/users/" + target.getUsername()).with(auth.bearer(moderator))).andExpect(status().isForbidden());
        assertThat(auditCount(moderator, target)).isZero();
    }

    @Test
    void detail_ofAUserWaitingForDeletion_isReadable() throws Exception {
        UserAccount target = testData.createUser();
        jdbc.update("UPDATE users SET deletion_requested_at = now() WHERE id = ?", target.getId());
        mockMvc.perform(get("/api/admin/users/" + target.getUsername()).with(auth.bearer(admin())))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PENDING_DELETION"));
    }

    @Test
    void theListRowHasNoEmail_andNeitherDtoHasForbiddenFields() {
        List<String> listFields = Arrays.stream(AdminUserSummaryDto.class.getRecordComponents()).map(RecordComponent::getName).toList();
        assertThat(listFields).noneMatch(n -> n.toLowerCase().contains("email"));
        Set<String> forbidden = Set.of("id", "passwordhash", "password", "token", "ip", "birthdate", "city", "location", "phone", "googleid");
        for (Class<?> dto : List.of(AdminUserSummaryDto.class, AdminUserDetailDto.class)) {
            assertThat(Arrays.stream(dto.getRecordComponents()).map(c -> c.getName().toLowerCase()).toList())
                    .doesNotContainAnyElementsOf(forbidden);
        }
        assertThat(Arrays.stream(AdminUserDetailDto.class.getRecordComponents()).map(RecordComponent::getName)).contains("email");
    }
}
