package io.github.yagogefaell.asaltamontes.admin.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.Date;
import java.time.Duration;
import java.time.LocalDate;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;

import io.github.yagogefaell.asaltamontes.admin.dto.AdminStatsDto;
import io.github.yagogefaell.asaltamontes.admin.service.AdminStatsService;
import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.support.StompTestClient;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;

/**
 * T46a: service status for the administration panel. The database is shared with the other tests, so every figure is
 * checked as a difference: read, create controlled data, read again (the cache is dropped between the two reads).
 */
class AdminStatsIT extends AbstractIntegrationTest {

    @Autowired private JdbcTemplate jdbc;
    @Autowired private AdminStatsService stats;
    @LocalServerPort private int port;

    private AdminStatsDto read() {
        stats.invalidate();
        return stats.stats();
    }

    private UserAccount withRole(String role) {
        UserAccount user = testData.createUser();
        jdbc.update("UPDATE users SET role = ? WHERE id = ?", role, user.getId());
        return user;
    }

    private UserAccount staffAccount() {
        UserAccount user = withRole("ADMIN");
        jdbc.update("UPDATE users SET account_type = 'STAFF' WHERE id = ?", user.getId());
        return user;
    }

    @Test
    void onlyAdmins_andTheStaffAccount_canReadIt() throws Exception {
        mockMvc.perform(get("/api/admin/stats")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/stats").with(auth.bearer(testData.createUser()))).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/stats").with(auth.bearer(withRole("MODERATOR")))).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/stats").with(auth.bearer(withRole("ADMIN"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.generatedAt").exists())
                .andExpect(jsonPath("$.users.total").isNumber())
                .andExpect(jsonPath("$.service.startedAt").exists());
        mockMvc.perform(get("/api/admin/stats").with(auth.bearer(staffAccount()))).andExpect(status().isOk());
    }

    @Test
    void userFigures_excludeStaffDeletedAndPendingDeletion() {
        AdminStatsDto before = read();

        testData.createUser();                                   // counts: total, 7 and 30 days
        UserAccount old = testData.createUser();                 // counts: total, 30 days
        jdbc.update("UPDATE users SET created_at = now() - interval '10 days' WHERE id = ?", old.getId());
        UserAccount suspended = testData.createUser();           // counts: total, 7, 30 days and suspended
        jdbc.update("UPDATE users SET suspended_permanently = true WHERE id = ?", suspended.getId());
        UserAccount tempSuspended = testData.createUser();       // suspended until tomorrow counts, until yesterday does not
        jdbc.update("UPDATE users SET suspended_until = now() + interval '1 day' WHERE id = ?", tempSuspended.getId());
        UserAccount suspensionOver = testData.createUser();
        jdbc.update("UPDATE users SET suspended_until = now() - interval '1 day' WHERE id = ?", suspensionOver.getId());
        UserAccount pending = testData.createUser();             // counts nowhere
        jdbc.update("UPDATE users SET deletion_requested_at = now(), suspended_permanently = true WHERE id = ?", pending.getId());
        UserAccount deleted = testData.createUser();
        jdbc.update("UPDATE users SET deleted_at = now() WHERE id = ?", deleted.getId());
        staffAccount();                                          // counts nowhere

        AdminStatsDto after = read();
        assertThat(after.users().total() - before.users().total()).isEqualTo(5);
        assertThat(after.users().new7Days() - before.users().new7Days()).isEqualTo(4);
        assertThat(after.users().new30Days() - before.users().new30Days()).isEqualTo(5);
        assertThat(after.users().suspended() - before.users().suspended()).isEqualTo(2);
    }

    @Test
    void activeUsers_useLastActiveOn_andIgnoreStaffAndPeopleWhoLeft() {
        AdminStatsDto before = read();
        LocalDate today = LocalDate.now();
        setActive(testData.createUser(), today);
        setActive(testData.createUser(), today.minusDays(6));
        setActive(testData.createUser(), today.minusDays(7));
        setActive(testData.createUser(), today.minusDays(29));
        setActive(testData.createUser(), today.minusDays(30));
        testData.createUser();                                   // never connected: null
        setActive(staffAccount(), today);
        UserAccount pending = testData.createUser();
        setActive(pending, today);
        jdbc.update("UPDATE users SET deletion_requested_at = now() WHERE id = ?", pending.getId());

        AdminStatsDto after = read();
        assertThat(after.activity().today() - before.activity().today()).isEqualTo(1);
        assertThat(after.activity().last7Days() - before.activity().last7Days()).isEqualTo(2);
        assertThat(after.activity().last30Days() - before.activity().last30Days()).isEqualTo(4);
    }

    @Test
    void chatEventsAndCommunities() {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        UUID conversation = testData.createPrivateConversation(ana, bea);
        long conversationId = jdbc.queryForObject("SELECT id FROM conversations WHERE public_id = ?", Long.class, conversation);
        AdminStatsDto before = read();

        message(conversationId, ana, "now()", "USER");
        message(conversationId, bea, "now()", "USER");
        message(conversationId, ana, "now() - interval '3 days'", "USER");
        message(conversationId, ana, "now() - interval '9 days'", "USER");
        jdbc.update("INSERT INTO messages (conversation_id, sender_id, content, sent_at, type, public_id) VALUES (?, NULL, 'sistema', now(), 'SYSTEM', ?)",
                conversationId, UUID.randomUUID());

        event(ana, "SCHEDULED", "now() + interval '2 days'", 3, "now()");        // upcoming, created now, 3 seats
        event(ana, "SCHEDULED", "now() + interval '5 days'", 4, "now() - interval '20 days'"); // upcoming, old, 4 seats
        event(ana, "CANCELLED", "now() + interval '2 days'", 2, "now()");        // cancelled: only "created"
        event(ana, "SCHEDULED", "now() - interval '1 day'", 6, "now() - interval '2 days'"); // past: only "created"

        testData.createCommunity(ana);
        long old = testData.createCommunity(ana).getId();
        jdbc.update("UPDATE communities SET created_at = now() - interval '40 days' WHERE id = ?", old);

        AdminStatsDto after = read();
        assertThat(after.chat().messagesToday() - before.chat().messagesToday()).isEqualTo(2);
        assertThat(after.chat().messages7Days() - before.chat().messages7Days()).isEqualTo(3);
        assertThat(after.events().upcoming() - before.events().upcoming()).isEqualTo(2);
        assertThat(after.events().created7Days() - before.events().created7Days()).isEqualTo(3);
        assertThat(after.events().seatsTaken() - before.events().seatsTaken()).isEqualTo(7);
        assertThat(after.communities().total() - before.communities().total()).isEqualTo(2);
        assertThat(after.communities().new30Days() - before.communities().new30Days()).isEqualTo(1);
    }

    @Test
    void moderationAndPushFigures() {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        long community = testData.createCommunity(ana).getId();
        AdminStatsDto before = read();

        jdbc.update("INSERT INTO reports (public_id, reporter_id, target_type, target_id, reason) VALUES (?, ?, 'USER', ?, 'SPAM')",
                UUID.randomUUID(), ana.getId(), bea.getId());
        jdbc.update("INSERT INTO reports (public_id, reporter_id, target_type, target_id, reason, status) VALUES (?, ?, 'USER', ?, 'SPAM', 'DISMISSED')",
                UUID.randomUUID(), bea.getId(), ana.getId());
        jdbc.update("INSERT INTO feedback (public_id, user_id, category, message) VALUES (?, ?, 'BUG', 'roto')", UUID.randomUUID(), ana.getId());
        jdbc.update("INSERT INTO feedback (public_id, user_id, category, message, status) VALUES (?, ?, 'IDEA', 'visto', 'SEEN')", UUID.randomUUID(), ana.getId());
        jdbc.update("INSERT INTO community_verification_requests (public_id, community_id, requested_by_id, reason, status) VALUES (?, ?, ?, 'oficial', 'PENDING')",
                UUID.randomUUID(), community, ana.getId());
        jdbc.update("INSERT INTO push_devices (public_id, user_id, channel, token, p256dh, auth, platform) VALUES (?, ?, 'WEB_PUSH', ?, 'k', 'a', 'WEB')",
                UUID.randomUUID(), ana.getId(), "https://push.example/" + UUID.randomUUID());
        jdbc.update("INSERT INTO push_devices (public_id, user_id, channel, token, platform) VALUES (?, ?, 'EXPO', ?, 'IOS')",
                UUID.randomUUID(), ana.getId(), "ExponentPushToken[" + UUID.randomUUID() + "]");

        AdminStatsDto after = read();
        assertThat(after.moderation().pendingReports() - before.moderation().pendingReports()).isEqualTo(1);
        assertThat(after.moderation().unseenFeedback() - before.moderation().unseenFeedback()).isEqualTo(1);
        assertThat(after.moderation().pendingVerifications() - before.moderation().pendingVerifications()).isEqualTo(1);
        assertThat(after.service().webPushDevices() - before.service().webPushDevices()).isEqualTo(1);
    }

    @Test
    void figuresAreCached_butConnectedNowIsNot() throws Exception {
        UserAccount admin = withRole("ADMIN");
        stats.invalidate();
        String first = mockMvc.perform(get("/api/admin/stats").with(auth.bearer(admin))).andReturn().getResponse().getContentAsString();
        long total = objectMapper.readTree(first).at("/users/total").asLong();
        int connected = objectMapper.readTree(first).at("/now/connectedUsers").asInt();

        testData.createUser();
        var user = testData.createUser();
        var connection = new StompTestClient(port, objectMapper).connect("Bearer " + auth.loginAs(user));
        try {
            await().atMost(Duration.ofSeconds(5)).until(() -> stats.stats().now().connectedUsers() == connected + 1);
            String second = mockMvc.perform(get("/api/admin/stats").with(auth.bearer(admin))).andReturn().getResponse().getContentAsString();
            // Same computation: same instant and same totals even though two users were created in between
            assertThat(objectMapper.readTree(second).at("/generatedAt")).isEqualTo(objectMapper.readTree(first).at("/generatedAt"));
            assertThat(objectMapper.readTree(second).at("/users/total").asLong()).isEqualTo(total);
            assertThat(objectMapper.readTree(second).at("/now/connectedUsers").asInt()).isEqualTo(connected + 1);
        } finally {
            connection.disconnect();
        }

        stats.invalidate();
        String third = mockMvc.perform(get("/api/admin/stats").with(auth.bearer(admin))).andReturn().getResponse().getContentAsString();
        assertThat(objectMapper.readTree(third).at("/users/total").asLong()).isGreaterThanOrEqualTo(total + 2);
    }

    private void setActive(UserAccount user, LocalDate day) {
        jdbc.update("UPDATE users SET last_active_on = ? WHERE id = ?", Date.valueOf(day), user.getId());
    }

    private void message(long conversationId, UserAccount sender, String sentAt, String type) {
        jdbc.update("INSERT INTO messages (conversation_id, sender_id, content, sent_at, type, public_id) VALUES (?, ?, 'hola', " + sentAt + ", ?, ?)",
                conversationId, sender.getId(), type, UUID.randomUUID());
    }

    private void event(UserAccount organizer, String status, String startsAt, int attendees, String createdAt) {
        jdbc.update("INSERT INTO events (public_id, title, type, status, starts_at, timezone, attendee_count, visibility, organizer_id, created_at) "
                + "VALUES (?, 'Quedada', 'MEETUP', ?, " + startsAt + ", 'Europe/Madrid', ?, 'PUBLIC', ?, " + createdAt + ")",
                UUID.randomUUID(), status, attendees, organizer.getId());
    }
}
