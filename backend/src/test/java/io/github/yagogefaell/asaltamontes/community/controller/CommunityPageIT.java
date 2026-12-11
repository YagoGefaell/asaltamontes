package io.github.yagogefaell.asaltamontes.community.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;

import io.github.yagogefaell.asaltamontes.community.domain.Community;
import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import io.github.yagogefaell.asaltamontes.user.service.BlockService;

/** T65a: the page of a community carries its captains and how many events it held in the last 30 days. */
class CommunityPageIT extends AbstractIntegrationTest {

    @Autowired private JdbcTemplate jdbc;
    @Autowired private BlockService blocks;

    @Test
    void captains_ownerFirstThenModerators_withoutPlainMembers() throws Exception {
        UserAccount owner = testData.createUser();
        Community community = testData.createCommunity(owner);
        UserAccount moderator = testData.createUser();
        UserAccount member = testData.createUser();
        UserAccount visitor = testData.createUser();
        join(moderator, community);
        join(member, community);
        makeModerator(community, moderator);

        page(visitor, community)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.captains.length()").value(2))
                .andExpect(jsonPath("$.captains[0].username").value(owner.getUsername()))
                .andExpect(jsonPath("$.captains[0].role").value("OWNER"))
                .andExpect(jsonPath("$.captains[1].username").value(moderator.getUsername()))
                .andExpect(jsonPath("$.captains[1].role").value("MODERATOR"))
                .andExpect(jsonPath("$.captains[0].id").doesNotExist());
    }

    @Test
    void captains_blockedEitherWayOrInactive_areNotShown() throws Exception {
        UserAccount owner = testData.createUser();
        Community community = testData.createCommunity(owner);
        UserAccount blockedMod = testData.createUser();
        UserAccount suspendedMod = testData.createUser();
        UserAccount visitor = testData.createUser();
        join(blockedMod, community);
        join(suspendedMod, community);
        makeModerator(community, blockedMod);
        makeModerator(community, suspendedMod);
        blocks.block(blockedMod.getId(), visitor.getUsername());
        jdbc.update("UPDATE users SET suspended_permanently = true WHERE id = ?", suspendedMod.getId());

        page(visitor, community)
                .andExpect(jsonPath("$.captains.length()").value(1))
                .andExpect(jsonPath("$.captains[0].username").value(owner.getUsername()));
    }

    @Test
    void privateCommunity_onlyItsMembersSeeTheCaptains() throws Exception {
        UserAccount owner = testData.createUser();
        Community community = testData.createCommunity(owner);
        UserAccount member = testData.createUser();
        join(member, community);
        jdbc.update("UPDATE communities SET visibility = 'PRIVATE' WHERE id = ?", community.getId());

        page(testData.createUser(), community).andExpect(jsonPath("$.captains.length()").value(0));
        page(member, community).andExpect(jsonPath("$.captains[0].username").value(owner.getUsername()));
    }

    @Test
    void eventsLast30Days_countsOnlyPublishedEventsThatAlreadyStartedInTheWindow() throws Exception {
        UserAccount owner = testData.createUser();
        Community community = testData.createCommunity(owner);
        Instant now = Instant.now();
        insertEvent(community, owner, "SCHEDULED", now.minus(10, ChronoUnit.DAYS), "COMMUNITY");
        insertEvent(community, owner, "SCHEDULED", now.minus(2, ChronoUnit.HOURS), "PUBLIC");
        insertEvent(community, owner, "SCHEDULED", now.minus(31, ChronoUnit.DAYS), "PUBLIC");
        insertEvent(community, owner, "SCHEDULED", now.plus(3, ChronoUnit.DAYS), "PUBLIC");
        insertEvent(community, owner, "DRAFT", now.minus(5, ChronoUnit.DAYS), "PUBLIC");
        insertEvent(community, owner, "CANCELLED", now.minus(5, ChronoUnit.DAYS), "PUBLIC");

        page(owner, community).andExpect(jsonPath("$.eventsLast30Days").value(2));
        // The members-only one is not counted for someone outside
        page(testData.createUser(), community).andExpect(jsonPath("$.eventsLast30Days").value(1));
        page(testData.createUser(), testData.createCommunity(testData.createUser()))
                .andExpect(jsonPath("$.eventsLast30Days").value(0));
    }

    @Test
    void anExpelledUser_seesNoCaptainsNorActivity() throws Exception {
        UserAccount owner = testData.createUser();
        Community community = testData.createCommunity(owner);
        UserAccount expelled = testData.createUser();
        join(expelled, community);
        insertEvent(community, owner, "SCHEDULED", Instant.now().minus(3, ChronoUnit.DAYS), "PUBLIC");
        jdbc.update("UPDATE community_members SET status = 'BANNED' WHERE community_id = ? AND user_account_id = ?",
                community.getId(), expelled.getId());

        page(expelled, community)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.captains.length()").value(0))
                .andExpect(jsonPath("$.eventsLast30Days").value(0));
    }

    @Test
    void theEditAnswer_doesNotCarryThePageFields() throws Exception {
        UserAccount owner = testData.createUser();
        Community community = testData.createCommunity(owner);

        mockMvc.perform(patch("/api/communities/" + community.getPublicId()).with(auth.bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"description\":\"Nueva\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.captains").doesNotExist())
                .andExpect(jsonPath("$.eventsLast30Days").doesNotExist());
    }

    private ResultActions page(UserAccount viewer, Community community) throws Exception {
        return mockMvc.perform(get("/api/communities/" + community.getSlug()).with(auth.bearer(viewer)));
    }

    private void join(UserAccount user, Community community) throws Exception {
        mockMvc.perform(post("/api/communities/" + community.getPublicId() + "/join").with(auth.bearer(user)))
                .andExpect(status().isCreated());
    }

    private void makeModerator(Community community, UserAccount user) {
        jdbc.update("UPDATE community_members SET role = 'MODERATOR' WHERE community_id = ? AND user_account_id = ?",
                community.getId(), user.getId());
    }

    private void insertEvent(Community community, UserAccount organizer, String status, Instant startsAt, String visibility) {
        jdbc.update("""
                INSERT INTO events (public_id, title, type, status, starts_at, timezone, visibility, organizer_id, community_id, created_at)
                VALUES (gen_random_uuid(), 'Quedada', 'MEETUP', ?, ?, 'Europe/Madrid', ?, ?, ?, now())
                """, status, Timestamp.from(startsAt), visibility, organizer.getId(), community.getId());
    }
}
