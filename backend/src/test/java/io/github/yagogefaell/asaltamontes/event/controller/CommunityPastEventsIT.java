package io.github.yagogefaell.asaltamontes.event.controller;

import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;

import io.github.yagogefaell.asaltamontes.community.domain.Community;
import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import io.github.yagogefaell.asaltamontes.user.service.BlockService;

/** T65b (D-053.5): the events of a community that are over, the most recent first, for the wall of its page. */
class CommunityPastEventsIT extends AbstractIntegrationTest {

    @Autowired private JdbcTemplate jdbc;
    @Autowired private BlockService blocks;

    @Test
    void onlyPublishedEventsAlreadyOver_mostRecentFirst() throws Exception {
        UserAccount owner = testData.createUser();
        Community community = testData.createCommunity(owner);
        Instant now = Instant.now();
        UUID older = insertEvent(community, owner, "SCHEDULED", now.minus(40, ChronoUnit.DAYS), "PUBLIC");
        UUID recent = insertEvent(community, owner, "SCHEDULED", now.minus(1, ChronoUnit.DAYS), "PUBLIC");
        insertEvent(community, owner, "SCHEDULED", now.minus(30, ChronoUnit.MINUTES), "PUBLIC"); // still on: upcoming
        insertEvent(community, owner, "SCHEDULED", now.plus(2, ChronoUnit.DAYS), "PUBLIC");
        insertEvent(community, owner, "DRAFT", now.minus(3, ChronoUnit.DAYS), "PUBLIC");
        insertEvent(community, owner, "CANCELLED", now.minus(3, ChronoUnit.DAYS), "PUBLIC");
        insertEvent(testData.createCommunity(owner), owner, "SCHEDULED", now.minus(2, ChronoUnit.DAYS), "PUBLIC");

        past(owner, community, "")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].id").value(contains(recent.toString(), older.toString())))
                .andExpect(jsonPath("$.totalElements").value(2));
        past(owner, community, "?size=1&page=1")
                .andExpect(jsonPath("$.content[*].id").value(contains(older.toString())));
    }

    @Test
    void sameVisibilityAsTheUpcomingOnes() throws Exception {
        UserAccount owner = testData.createUser();
        UserAccount member = testData.createUser();
        UserAccount outsider = testData.createUser();
        UserAccount expelled = testData.createUser();
        UserAccount blocker = testData.createUser();
        Community community = testData.createCommunity(owner);
        join(member, community);
        join(expelled, community);
        Instant when = Instant.now().minus(2, ChronoUnit.DAYS);
        UUID open = insertEvent(community, owner, "SCHEDULED", when, "PUBLIC");
        UUID membersOnly = insertEvent(community, owner, "SCHEDULED", when.minus(1, ChronoUnit.DAYS), "COMMUNITY");
        jdbc.update("UPDATE community_members SET status = 'BANNED' WHERE community_id = ? AND user_account_id = ?",
                community.getId(), expelled.getId());
        blocks.block(blocker.getId(), owner.getUsername());

        past(member, community, "").andExpect(jsonPath("$.content[*].id").value(contains(open.toString(), membersOnly.toString())));
        past(outsider, community, "").andExpect(jsonPath("$.content[*].id").value(contains(open.toString())));
        // D-078: an expelled user sees nothing of it; D-022: nothing of someone blocked
        past(expelled, community, "").andExpect(jsonPath("$.content.length()").value(0));
        past(blocker, community, "").andExpect(jsonPath("$.content.length()").value(0));
        // The internal id never goes out (D-021)
        past(member, community, "").andExpect(jsonPath("$.content[0].communityId").doesNotExist());

        mockMvc.perform(get("/api/communities/{s}/events/past", "no-existe").with(auth.bearer(member)))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/communities/{s}/events/past", community.getSlug())).andExpect(status().isUnauthorized());
    }

    private ResultActions past(UserAccount viewer, Community community, String query) throws Exception {
        return mockMvc.perform(get("/api/communities/" + community.getSlug() + "/events/past" + query)
                .with(auth.bearer(viewer)));
    }

    private void join(UserAccount user, Community community) throws Exception {
        mockMvc.perform(post("/api/communities/" + community.getPublicId() + "/join").with(auth.bearer(user)))
                .andExpect(status().isCreated());
    }

    private UUID insertEvent(Community community, UserAccount organizer, String status, Instant startsAt, String visibility) {
        return jdbc.queryForObject("""
                INSERT INTO events (public_id, title, type, status, starts_at, timezone, visibility, organizer_id, community_id, created_at)
                VALUES (gen_random_uuid(), 'Quedada', 'MEETUP', ?, ?, 'Europe/Madrid', ?, ?, ?, now())
                RETURNING public_id
                """, UUID.class, status, Timestamp.from(startsAt), visibility, organizer.getId(), community.getId());
    }
}
