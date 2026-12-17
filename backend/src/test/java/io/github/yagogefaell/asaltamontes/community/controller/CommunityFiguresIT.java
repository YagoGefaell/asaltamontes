package io.github.yagogefaell.asaltamontes.community.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.Timestamp;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;

import io.github.yagogefaell.asaltamontes.community.domain.Community;
import io.github.yagogefaell.asaltamontes.community.service.CommunityService;
import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;

/**
 * T69c-2: «Cifras de la comunidad». Only the owner and moderators of a verified community read them; the figures are
 * the panel ones (T69c) restricted to the events of the community. Events go on past Wednesdays at 10:00 in Madrid
 * (week -k = k weeks before the current one, index 11 - k).
 */
class CommunityFiguresIT extends AbstractIntegrationTest {

    private static final ZoneId MADRID = ZoneId.of("Europe/Madrid");

    @Autowired private JdbcTemplate jdbc;
    @Autowired private CommunityService communityService;

    private static String url(Community community) {
        return "/api/communities/" + community.getSlug() + "/figures";
    }

    private ResultActions read(UserAccount user, Community community) throws Exception {
        return mockMvc.perform(get(url(community)).with(auth.bearer(user)));
    }

    private UserAccount member(Community community, String role) {
        UserAccount user = testData.createUser();
        communityService.joinCommunity(community.getPublicId(), user);
        jdbc.update("UPDATE community_members SET role = ? WHERE user_account_id = ? AND community_id = ?",
                role, user.getId(), community.getId());
        return user;
    }

    private void verify(Community community) {
        jdbc.update("UPDATE communities SET verified_at = now() WHERE id = ?", community.getId());
    }

    private static Instant wednesday(int weeksAgo) {
        LocalDate monday = LocalDate.now(MADRID).with(DayOfWeek.MONDAY).minusWeeks(weeksAgo);
        return monday.plusDays(2).atTime(LocalTime.of(10, 0)).atZone(MADRID).toInstant();
    }

    private static String at(String list, int weeksAgo) {
        return "$." + list + "[" + (11 - weeksAgo) + "]";
    }

    private long event(UserAccount organizer, String status, Instant startsAt, Long communityId) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO events (public_id, title, type, status, starts_at, timezone, visibility, organizer_id, created_at,
                                    city, community_id, hosted_by_community)
                VALUES (?, 'Quedada', 'MEETUP', ?, ?, 'Europe/Madrid', ?, ?, now(), 'Vigo', ?, false)
                """, id, status, Timestamp.from(startsAt), communityId == null ? "PUBLIC" : "COMMUNITY",
                organizer.getId(), communityId);
        return jdbc.queryForObject("SELECT id FROM events WHERE public_id = ?", Long.class, id);
    }

    /** {@code attended}: true, false or null (not confirmed). */
    private void attendee(long eventId, UserAccount user, Boolean attended) {
        Timestamp joined = Timestamp.from(Instant.now().minus(Duration.ofDays(90)));
        jdbc.update("""
                INSERT INTO event_attendees (event_id, user_id, status, joined_at, attended, attended_source, attended_at)
                VALUES (?, ?, 'GOING', ?, ?, ?, ?)
                """, eventId, user.getId(), joined, attended, attended == null ? null : "SELF", attended == null ? null : joined);
    }

    private void went(long eventId, UserAccount... users) {
        for (UserAccount user : users) {
            attendee(eventId, user, true);
        }
    }

    @Test
    void onlyCaptainsOfAVerifiedCommunity_readThem() throws Exception {
        UserAccount owner = testData.createUser();
        Community community = testData.createCommunity(owner);
        UserAccount captain = member(community, "MODERATOR");
        UserAccount plain = member(community, "MEMBER");
        UserAccount banned = member(community, "MODERATOR");
        jdbc.update("UPDATE community_members SET status = 'BANNED' WHERE user_account_id = ?", banned.getId());
        UserAccount stranger = testData.createUser();

        mockMvc.perform(get(url(community))).andExpect(status().isUnauthorized());
        // Not verified: not even the owner
        read(owner, community).andExpect(status().isForbidden());
        read(captain, community).andExpect(status().isForbidden());

        verify(community);
        read(owner, community).andExpect(status().isOk()).andExpect(jsonPath("$.weeks.length()").value(12));
        read(captain, community).andExpect(status().isOk()).andExpect(jsonPath("$.uniqueAttendees.length()").value(12));
        read(plain, community).andExpect(status().isForbidden());
        read(stranger, community).andExpect(status().isForbidden()); // public: she sees it, she is no captain
        read(banned, community).andExpect(status().isNotFound()); // D-078, even a banned moderator

        // Private: whoever cannot see it gets the 404 of one that does not exist
        jdbc.update("UPDATE communities SET visibility = 'PRIVATE' WHERE id = ?", community.getId());
        read(stranger, community).andExpect(status().isNotFound());
        read(banned, community).andExpect(status().isNotFound());
        read(plain, community).andExpect(status().isForbidden());
        read(owner, community).andExpect(status().isOk());

        mockMvc.perform(get("/api/communities/no-existe-" + UUID.randomUUID() + "/figures").with(auth.bearer(owner)))
                .andExpect(status().isNotFound());
        // Losing the seal closes them again
        jdbc.update("UPDATE communities SET verified_at = NULL WHERE id = ?", community.getId());
        read(owner, community).andExpect(status().isForbidden());
    }

    @Test
    void figures_countOnlyTheEventsOfTheCommunity_andConfirmedAttendance() throws Exception {
        UserAccount owner = testData.createUser();
        Community community = testData.createCommunity(owner);
        Community other = testData.createCommunity(testData.createUser());
        verify(community);
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        UserAccount cris = testData.createUser();
        UserAccount dani = testData.createUser();
        UserAccount organizer = testData.createUser();

        // Week -1: two events of the community; ana in both counts once; a «no» and a «sin confirmar» do not count
        long first = event(owner, "SCHEDULED", wednesday(1), community.getId());
        went(first, ana, bea);
        attendee(first, cris, false);
        attendee(first, dani, null);
        went(event(organizer, "SCHEDULED", wednesday(1), community.getId()), ana);
        // Week -3: one more by the owner
        went(event(owner, "SCHEDULED", wednesday(3), community.getId()), dani);
        // Never counted: another community, no community, a cancelled event, a draft and an event still to come
        went(event(organizer, "SCHEDULED", wednesday(1), other.getId()), cris);
        went(event(organizer, "SCHEDULED", wednesday(1), null), cris);
        went(event(organizer, "CANCELLED", wednesday(2), community.getId()), cris);
        went(event(organizer, "DRAFT", wednesday(2), community.getId()), cris);
        event(organizer, "SCHEDULED", Instant.now().plus(Duration.ofDays(3)), community.getId());

        read(owner, community)
                .andExpect(status().isOk())
                .andExpect(jsonPath(at("uniqueAttendees", 1)).value(2))
                .andExpect(jsonPath(at("uniqueAttendees", 2)).value(0))
                .andExpect(jsonPath(at("uniqueAttendees", 3)).value(1))
                .andExpect(jsonPath(at("celebratedEvents", 1)).value(2))
                .andExpect(jsonPath(at("celebratedEvents", 2)).value(0))
                .andExpect(jsonPath(at("celebratedEvents", 3)).value(1))
                .andExpect(jsonPath(at("activeOrganizers", 4)).value(0))
                .andExpect(jsonPath(at("activeOrganizers", 3)).value(1))
                .andExpect(jsonPath(at("activeOrganizers", 1)).value(2))
                .andExpect(jsonPath(at("activeOrganizers", 0)).value(2))
                // Only counts: no names, usernames or ids anywhere in the answer
                .andExpect(jsonPath("$.length()").value(4));
    }
}
