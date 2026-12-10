package io.github.yagogefaell.asaltamontes.event.controller;

import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;

import io.github.yagogefaell.asaltamontes.community.domain.Community;
import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import io.github.yagogefaell.asaltamontes.user.service.BlockService;

/**
 * T90 (D-072): in public, only how many events she went to; which ones, only for herself and her friends. Her followers
 * and following, counters and lists, are hers alone.
 */
class ProfileAttendedIT extends AbstractIntegrationTest {

    @Autowired private JdbcTemplate jdbc;
    @Autowired private BlockService blockService;

    @Test
    void everybodySeesTheNumber_onlySheAndHerFriendsSeeWhichOnes() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount org = testData.createUser();
        UserAccount friend = testData.createUser();
        UserAccount follower = testData.createUser();
        UserAccount stranger = testData.createUser();
        follow(friend, ana);
        follow(ana, friend);
        follow(follower, ana);

        UUID older = went(ana, org, "Hace una semana", 7, true);
        UUID recent = went(ana, org, "Ayer", 1, true);
        went(ana, org, "No fue", 2, false);
        went(ana, org, "Sin contestar", 3, null);
        UUID cancelled = went(ana, org, "Cancelada", 4, true);
        jdbc.update("UPDATE events SET status = 'CANCELLED', cancelled_at = now() WHERE public_id = ?", cancelled);

        // The number, for everybody; the counters of followers and following, for nobody else
        for (UserAccount viewer : List.of(stranger, follower, friend)) {
            profile(viewer, ana).andExpect(status().isOk())
                    .andExpect(jsonPath("$.attendedCount").value(2))
                    .andExpect(jsonPath("$.followersCount").doesNotExist())
                    .andExpect(jsonPath("$.followingCount").doesNotExist());
        }
        mockMvc.perform(get("/api/users/me").with(auth.bearer(ana)))
                .andExpect(jsonPath("$.attendedCount").value(2))
                .andExpect(jsonPath("$.followersCount").value(2))
                .andExpect(jsonPath("$.followingCount").value(1));

        // Which ones: herself and her friend, the most recent first; a one-way follower and a stranger, 403
        profile(stranger, ana).andExpect(jsonPath("$.canViewAttended").value(false));
        profile(follower, ana).andExpect(jsonPath("$.canViewAttended").value(false));
        profile(friend, ana).andExpect(jsonPath("$.canViewAttended").value(true));
        profile(ana, ana).andExpect(jsonPath("$.canViewAttended").value(true));
        for (UserAccount viewer : List.of(ana, friend)) {
            attended(viewer, ana).andExpect(status().isOk())
                    .andExpect(jsonPath("$.content[*].id").value(contains(recent.toString(), older.toString())))
                    .andExpect(jsonPath("$.totalElements").value(2));
        }
        attended(follower, ana).andExpect(status().isForbidden());
        attended(stranger, ana).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/users/{u}/events/attended", ana.getUsername())).andExpect(status().isUnauthorized());
    }

    @Test
    void aFriendOnlySeesTheEventsSheCanSee_butTheNumberCountsThemAll() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount owner = testData.createUser();
        UserAccount friend = testData.createUser();
        follow(friend, ana);
        follow(ana, friend);
        Community community = testData.createCommunity(owner);
        UUID open = went(ana, owner, "Abierta", 2, true);
        UUID membersOnly = went(ana, owner, "Solo miembros", 1, true);
        jdbc.update("UPDATE events SET visibility = 'COMMUNITY', community_id = ? WHERE public_id = ?",
                community.getId(), membersOnly);

        profile(friend, ana).andExpect(jsonPath("$.attendedCount").value(2));
        attended(friend, ana).andExpect(jsonPath("$.content[*].id").value(contains(open.toString())));
        // She is in it, so she keeps seeing it (T94)
        attended(ana, ana).andExpect(jsonPath("$.content[*].id").value(contains(membersOnly.toString(), open.toString())));
    }

    @Test
    void aBlockEitherWay_looksLikeAnUnknownUser() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        follow(bea, ana);
        follow(ana, bea);
        blockService.block(ana.getId(), bea.getUsername());

        attended(bea, ana).andExpect(status().isNotFound());
        attended(ana, bea).andExpect(status().isNotFound());
        attended(bea, testData.createUser()).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/users/{u}/events/attended", "nadie-" + UUID.randomUUID()).with(auth.bearer(bea)))
                .andExpect(status().isNotFound());
    }

    @Test
    void theListsOfFollowersAndFollowing_areHersAlone() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount friend = testData.createUser();
        follow(friend, ana);
        follow(ana, friend);

        for (String list : List.of("followers", "following")) {
            mockMvc.perform(get("/api/users/" + list + "/{u}", ana.getUsername()).with(auth.bearer(friend)))
                    .andExpect(status().isForbidden());
            // Unknown accounts get the same answer: it does not tell who exists
            mockMvc.perform(get("/api/users/" + list + "/{u}", "nadie-" + UUID.randomUUID()).with(auth.bearer(friend)))
                    .andExpect(status().isForbidden());
            mockMvc.perform(get("/api/users/" + list + "/{u}", ana.getUsername().toUpperCase()).with(auth.bearer(ana)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content[*].username").value(contains(friend.getUsername())));
            mockMvc.perform(get("/api/users/" + list).with(auth.bearer(ana)))
                    .andExpect(jsonPath("$.content[*].username").value(contains(friend.getUsername())));
        }
    }

    /** She went ({@code attended}: true, false or null without answering) to an event of {@code org} {@code daysAgo} days ago. */
    private UUID went(UserAccount user, UserAccount org, String title, int daysAgo, Boolean attended) throws Exception {
        String response = mockMvc.perform(post("/api/events").with(auth.bearer(org)).contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("title", title, "type", "MEETUP", "timezone", "Europe/Madrid",
                                "startsAt", Instant.now().plus(3, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS).toString()))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        UUID id = UUID.fromString(objectMapper.readTree(response).get("id").asText());
        mockMvc.perform(post("/api/events/" + id + "/join").with(auth.bearer(user))).andExpect(status().isOk());
        jdbc.update("""
                UPDATE events SET starts_at = now() - make_interval(days => ?) - interval '4 hours',
                                  celebrated_at = now() - make_interval(days => ?) WHERE public_id = ?""", daysAgo, daysAgo, id);
        if (attended != null) {
            jdbc.update("""
                    UPDATE event_attendees SET attended = ?, attended_source = 'SELF', attended_at = now()
                    WHERE user_id = ? AND event_id = (SELECT id FROM events WHERE public_id = ?)""", attended, user.getId(), id);
        }
        return id;
    }

    private void follow(UserAccount who, UserAccount target) throws Exception {
        mockMvc.perform(post("/api/users/follow/{u}", target.getUsername()).with(auth.bearer(who)))
                .andExpect(status().isOk());
    }

    private ResultActions profile(UserAccount viewer, UserAccount owner) throws Exception {
        return mockMvc.perform(get("/api/users/{u}", owner.getUsername()).with(auth.bearer(viewer)));
    }

    private ResultActions attended(UserAccount viewer, UserAccount owner) throws Exception {
        return mockMvc.perform(get("/api/users/{u}/events/attended", owner.getUsername()).with(auth.bearer(viewer)));
    }
}
