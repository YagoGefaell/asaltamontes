package io.github.yagogefaell.asaltamontes.admin.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.Timestamp;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import io.github.yagogefaell.asaltamontes.admin.dto.AdminMetricsDto;
import io.github.yagogefaell.asaltamontes.admin.service.AdminMetricsService;
import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;

/**
 * T69c: the metrics of the panel with data spread over several weeks. The database is shared with the other tests, so
 * each test has its own city (its zone figures are only its own) and the global figures are checked as differences.
 * Events go on past Wednesdays at 10:00 in Madrid (week -k = k weeks before the current one, index 11 - k).
 */
class AdminMetricsIT extends AbstractIntegrationTest {

    private static final ZoneId MADRID = ZoneId.of("Europe/Madrid");

    @Autowired private JdbcTemplate jdbc;
    @Autowired private AdminMetricsService metrics;

    private AdminMetricsDto read() {
        metrics.invalidate();
        return metrics.metrics();
    }

    private UserAccount withRole(String role) {
        UserAccount user = testData.createUser();
        jdbc.update("UPDATE users SET role = ? WHERE id = ?", role, user.getId());
        return user;
    }

    private static Instant wednesday(int weeksAgo) {
        LocalDate monday = LocalDate.now(MADRID).with(DayOfWeek.MONDAY).minusWeeks(weeksAgo);
        return monday.plusDays(2).atTime(LocalTime.of(10, 0)).atZone(MADRID).toInstant();
    }

    private static int index(int weeksAgo) {
        return 11 - weeksAgo;
    }

    private static AdminMetricsDto.Zone zone(AdminMetricsDto dto, String name) {
        return dto.zones().stream().filter(z -> name.equals(z.name())).findFirst().orElseThrow();
    }

    private long event(UserAccount organizer, String status, Instant startsAt, String city, Long communityId, boolean hosted) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO events (public_id, title, type, status, starts_at, timezone, visibility, organizer_id, created_at,
                                    city, community_id, hosted_by_community)
                VALUES (?, 'Quedada', 'MEETUP', ?, ?, 'Europe/Madrid', ?, ?, now(), ?, ?, ?)
                """, id, status, Timestamp.from(startsAt), communityId == null ? "PUBLIC" : "COMMUNITY", organizer.getId(),
                city, communityId, hosted);
        return jdbc.queryForObject("SELECT id FROM events WHERE public_id = ?", Long.class, id);
    }

    /** {@code attended}: true, false or null (not confirmed). */
    private void attendee(long eventId, UserAccount user, String status, Instant joinedAt, Boolean attended) {
        jdbc.update("""
                INSERT INTO event_attendees (event_id, user_id, status, joined_at, attended, attended_source, attended_at)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """, eventId, user.getId(), status, Timestamp.from(joinedAt), attended,
                attended == null ? null : "SELF", attended == null ? null : Timestamp.from(joinedAt));
    }

    private void went(long eventId, UserAccount... users) {
        for (UserAccount user : users) {
            attendee(eventId, user, "GOING", Instant.now().minus(Duration.ofDays(90)), true);
        }
    }

    @Test
    void onlyAdmins_canReadIt() throws Exception {
        mockMvc.perform(get("/api/admin/metrics")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/metrics").with(auth.bearer(testData.createUser()))).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/metrics").with(auth.bearer(withRole("MODERATOR")))).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/metrics").with(auth.bearer(withRole("ADMIN"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.weeks.length()").value(12))
                .andExpect(jsonPath("$.months.length()").value(3))
                .andExpect(jsonPath("$.total.uniqueAttendees.length()").value(12))
                .andExpect(jsonPath("$.gateA.goalWeeks").value(4));
    }

    @Test
    void cityFigures_countOnlyConfirmedAttendance_perWeek() {
        String city = testData.uniqueName("Ciudad");
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        UserAccount cris = testData.createUser();
        UserAccount dani = testData.createUser();
        UserAccount eva = testData.createUser();
        UserAccount organizer = testData.createUser();
        UserAccount other = testData.createUser();
        AdminMetricsDto before = read();

        // Week -1: two events at the same time; 3 people confirmed (ana in both), one said no, one did not answer
        long first = event(organizer, "SCHEDULED", wednesday(1), city, null, false);
        went(first, ana, bea, cris);
        attendee(first, dani, "GOING", wednesday(2), false);
        attendee(first, eva, "GOING", wednesday(2), null);
        went(event(organizer, "SCHEDULED", wednesday(1), city, null, false), ana);
        // Week -3: ana and dani, by another organizer; ana goes again 14 days later, dani's «no» of week -1 is no return
        went(event(other, "SCHEDULED", wednesday(3), " " + city + " ", null, false), ana, dani);
        // Never counted: a cancelled event and a draft
        went(event(other, "CANCELLED", wednesday(2), city, null, false), cris);
        went(event(other, "DRAFT", wednesday(2), city, null, false), dani);

        AdminMetricsDto after = read();
        AdminMetricsDto.Zone mine = zone(after, city);
        assertThat(mine.uniqueAttendees().get(index(1))).isEqualTo(3);
        assertThat(mine.uniqueAttendees().get(index(2))).isZero();
        assertThat(mine.uniqueAttendees().get(index(3))).isEqualTo(2);
        assertThat(mine.celebratedEvents().get(index(1))).isEqualTo(2);
        assertThat(mine.activeEvents().get(index(1))).isEqualTo(1);
        assertThat(mine.celebratedEvents().get(index(3))).isEqualTo(1);
        assertThat(mine.activeEvents().get(index(3))).isZero();
        assertThat(mine.celebratedEvents().get(index(2))).isZero();
        // Organizers with an event over in the 30 days up to the end of the week (the current one: up to now)
        assertThat(mine.activeOrganizers().get(index(4))).isZero();
        assertThat(mine.activeOrganizers().get(index(3))).isEqualTo(1);
        assertThat(mine.activeOrganizers().get(index(1))).isEqualTo(2);
        assertThat(mine.activeOrganizers().get(index(0))).isEqualTo(2);

        YearMonth monthOfFirst = YearMonth.from(wednesday(1).atZone(MADRID));
        int month = after.months().indexOf(monthOfFirst);
        boolean sameMonth = monthOfFirst.equals(YearMonth.from(wednesday(3).atZone(MADRID)));
        assertThat(mine.uniqueAttendeesByMonth().get(month)).isEqualTo(sameMonth ? 4 : 3);

        // The total has every city (people counted once)
        assertThat(after.total().uniqueAttendees().get(index(1)) - before.total().uniqueAttendees().get(index(1))).isEqualTo(3);
        assertThat(after.total().activeEvents().get(index(1)) - before.total().activeEvents().get(index(1))).isEqualTo(1);

        // Repetition: of the 2 of week -3, ana went again within 30 days; nobody of week -1 has gone again yet
        assertThat(after.cohorts().attendees().get(index(3)) - before.cohorts().attendees().get(index(3))).isEqualTo(2);
        assertThat(after.cohorts().returned30Days().get(index(3)) - before.cohorts().returned30Days().get(index(3))).isEqualTo(1);
        assertThat(after.cohorts().attendees().get(index(1)) - before.cohorts().attendees().get(index(1))).isEqualTo(3);
        assertThat(after.cohorts().returned30Days().get(index(1)) - before.cohorts().returned30Days().get(index(1))).isZero();
    }

    @Test
    void theZoneOfTheCommunity_winsOverTheCityOfTheEvent() {
        String zoneName = testData.uniqueName("Zona");
        jdbc.update("""
                INSERT INTO zones (public_id, name, slug, center_lat, center_lng, radius_km, country)
                VALUES (gen_random_uuid(), ?, ?, 10, 10, 5, 'ES')
                """, zoneName, zoneName.toLowerCase());
        UserAccount owner = testData.createUser();
        long community = testData.createCommunity(owner).getId();
        jdbc.update("UPDATE communities SET zone_id = (SELECT id FROM zones WHERE name = ?) WHERE id = ?", zoneName, community);
        String city = testData.uniqueName("Pueblo");

        went(event(owner, "SCHEDULED", wednesday(2), city, community, true), testData.createUser());

        AdminMetricsDto after = read();
        assertThat(zone(after, zoneName).uniqueAttendees().get(index(2))).isEqualTo(1);
        assertThat(after.zones()).noneMatch(z -> city.equals(z.name()));
    }

    @Test
    void aCity_isOneWhateverItsCase_andIsNamedByItsZone() {
        // BUG-217: «vigo» written by hand is the zone «Vigo», not another city
        String zoneName = testData.uniqueName("Zonacaso");
        jdbc.update("""
                INSERT INTO zones (public_id, name, slug, center_lat, center_lng, radius_km, country)
                VALUES (gen_random_uuid(), ?, ?, 10, 10, 5, 'ES')
                """, zoneName, zoneName.toLowerCase());
        UserAccount owner = testData.createUser();
        long community = testData.createCommunity(owner).getId();
        jdbc.update("UPDATE communities SET zone_id = (SELECT id FROM zones WHERE name = ?) WHERE id = ?", zoneName, community);
        went(event(owner, "SCHEDULED", wednesday(2), "Otro", community, true), testData.createUser());
        went(event(owner, "SCHEDULED", wednesday(2), zoneName.toLowerCase(), null, false), testData.createUser());
        went(event(owner, "SCHEDULED", wednesday(2), " " + zoneName.toUpperCase(), null, false), testData.createUser());
        // Without a zone: shown capitalized, whichever way it was written first
        String city = testData.uniqueName("Villacaso");
        went(event(owner, "SCHEDULED", wednesday(2), city.toLowerCase(), null, false), testData.createUser());
        went(event(owner, "SCHEDULED", wednesday(2), city, null, false), testData.createUser());

        AdminMetricsDto after = read();
        assertThat(zone(after, zoneName).uniqueAttendees().get(index(2))).isEqualTo(3);
        assertThat(zone(after, zoneName).celebratedEvents().get(index(2))).isEqualTo(3);
        assertThat(zone(after, city).uniqueAttendees().get(index(2))).isEqualTo(2);
        assertThat(after.zones()).noneMatch(z -> zoneName.equalsIgnoreCase(z.name()) && !zoneName.equals(z.name()));
        assertThat(after.zones()).noneMatch(z -> city.toLowerCase().equals(z.name()));
    }

    @Test
    void signUpCohorts_activationAndFirstAttendance() {
        AdminMetricsDto before = read();
        Instant signUp = wednesday(2);
        UserAccount activated = cohortUser(signUp);
        UserAccount late = cohortUser(signUp);
        UserAccount maybe = cohortUser(signUp);
        UserAccount organizer = testData.createUser();

        long soon = event(organizer, "SCHEDULED", signUp.plus(Duration.ofDays(3)), "Cohorte", null, false);
        attendee(soon, activated, "GOING", signUp.plus(Duration.ofDays(2)), true);
        attendee(soon, maybe, "MAYBE", signUp.plus(Duration.ofDays(1)), null);
        long later = event(organizer, "SCHEDULED", signUp.plus(Duration.ofDays(12)), "Cohorte", null, false);
        attendee(later, late, "GOING", signUp.plus(Duration.ofDays(10)), null);

        AdminMetricsDto after = read();
        int i = index(2);
        assertThat(after.cohorts().newUsers().get(i) - before.cohorts().newUsers().get(i)).isEqualTo(3);
        assertThat(after.cohorts().activated7Days().get(i) - before.cohorts().activated7Days().get(i)).isEqualTo(1);
        assertThat(after.cohorts().firstAttendance14Days().get(i) - before.cohorts().firstAttendance14Days().get(i)).isEqualTo(1);
    }

    /** {@code users.created_at} is a timestamp in the zone of the JVM. */
    private UserAccount cohortUser(Instant createdAt) {
        UserAccount user = testData.createUser();
        jdbc.update("UPDATE users SET created_at = ? WHERE id = ?",
                LocalDateTime.ofInstant(createdAt, ZoneId.systemDefault()), user.getId());
        return user;
    }

    @Test
    void gateA_isTheStreakOfWeeksWithThreeAtTheOfficialEventOfVigo() {
        UserAccount owner = testData.createUser();
        long official = testData.createCommunity(owner).getId();
        jdbc.update("UPDATE communities SET zone_id = (SELECT id FROM zones WHERE slug = 'vigo'), verified_at = now() WHERE id = ?", official);
        long notOfficial = testData.createCommunity(owner).getId();
        jdbc.update("UPDATE communities SET zone_id = (SELECT id FROM zones WHERE slug = 'vigo') WHERE id = ?", notOfficial);
        UserAccount a = testData.createUser();
        UserAccount b = testData.createUser();
        UserAccount c = testData.createUser();

        for (int weeksAgo = 1; weeksAgo <= 3; weeksAgo++) {
            went(event(owner, "SCHEDULED", wednesday(weeksAgo), null, official, true), a, b, c);
        }
        went(event(owner, "SCHEDULED", wednesday(4), null, official, true), a, b);          // only 2: breaks the streak
        went(event(owner, "SCHEDULED", wednesday(5), null, official, true), a, b, c);
        went(event(owner, "SCHEDULED", wednesday(4), null, notOfficial, true), a, b, c);     // not official

        AdminMetricsDto.GateA gate = read().gateA();
        assertThat(gate.streakWeeks()).isEqualTo(3);
        assertThat(gate.goalWeeks()).isEqualTo(4);
        assertThat(gate.metByWeek().get(index(1))).isTrue();
        assertThat(gate.metByWeek().get(index(3))).isTrue();
        assertThat(gate.metByWeek().get(index(4))).isFalse();
        assertThat(gate.metByWeek().get(index(5))).isTrue();
    }

    @Test
    void duplicatesEventMark_onlyAdmins_seenOnlyByAdmins_andCountedPerWeek() throws Exception {
        UserAccount author = testData.createUser();
        UserAccount admin = withRole("ADMIN");
        UUID post = UUID.randomUUID();
        jdbc.update("INSERT INTO posts (public_id, author_id, body) VALUES (?, ?, 'Quedamos el sábado a las 9')", post, author.getId());
        String path = "/api/admin/posts/" + post + "/duplicates-event";
        AdminMetricsDto before = read();

        mockMvc.perform(put(path)).andExpect(status().isUnauthorized());
        mockMvc.perform(put(path).with(auth.bearer(author))).andExpect(status().isForbidden());
        mockMvc.perform(put(path).with(auth.bearer(withRole("MODERATOR")))).andExpect(status().isForbidden());
        mockMvc.perform(put("/api/admin/posts/" + UUID.randomUUID() + "/duplicates-event").with(auth.bearer(admin)))
                .andExpect(status().isNotFound());

        mockMvc.perform(put(path).with(auth.bearer(admin))).andExpect(status().isNoContent());
        mockMvc.perform(put(path).with(auth.bearer(admin))).andExpect(status().isNoContent());   // again: nothing changes
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM admin_audit_log WHERE action = 'POST_DUPLICATE_MARKED' AND target_public_id = ?",
                Long.class, post)).isEqualTo(1);

        // Only an ADMIN gets the mark; the author (and anyone else) gets null
        mockMvc.perform(get("/api/posts/" + post).with(auth.bearer(admin))).andExpect(jsonPath("$.duplicatesEvent").value(true));
        mockMvc.perform(get("/api/posts/" + post).with(auth.bearer(author))).andExpect(jsonPath("$.duplicatesEvent").doesNotExist());

        // The cache is dropped after the change: the next read already counts it, in the week of the post (this one)
        AdminMetricsDto marked = metrics.metrics();
        assertThat(marked.duplicatedAsPost().get(11) - before.duplicatedAsPost().get(11)).isEqualTo(1);

        mockMvc.perform(delete(path).with(auth.bearer(admin))).andExpect(status().isNoContent());
        mockMvc.perform(get("/api/posts/" + post).with(auth.bearer(admin))).andExpect(jsonPath("$.duplicatesEvent").value(false));
        assertThat(metrics.metrics().duplicatedAsPost().get(11)).isEqualTo(before.duplicatedAsPost().get(11));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM admin_audit_log WHERE action = 'POST_DUPLICATE_UNMARKED' AND target_public_id = ?",
                Long.class, post)).isEqualTo(1);

        jdbc.update("UPDATE posts SET deleted_at = now() WHERE public_id = ?", post);
        mockMvc.perform(put(path).with(auth.bearer(admin))).andExpect(status().isNotFound());
    }
}
