package io.github.yagogefaell.asaltamontes.recommendation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import com.fasterxml.jackson.databind.JsonNode;

import io.github.yagogefaell.asaltamontes.community.domain.Community;
import io.github.yagogefaell.asaltamontes.community.service.CommunityModerationService;
import io.github.yagogefaell.asaltamontes.community.service.CommunityService;
import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import io.github.yagogefaell.asaltamontes.user.service.BlockService;

/** T32a: GET /api/recommendations/communities (visibility rules, order, cursor) and the activity aggregates job. */
class CommunityRecommendationsIT extends AbstractIntegrationTest {

    @Autowired private JdbcTemplate jdbc;
    @Autowired private CommunityService communityService;
    @Autowired private CommunityModerationService moderation;
    @Autowired private BlockService blocks;
    @Autowired private CommunityActivityStatsJob job;

    // ---- visibility ----

    @Test
    void neverRecommendsWhatSheCannotOrShouldNotJoin() throws Exception {
        UserAccount me = testData.createUser();
        UserAccount other = testData.createUser();

        Community visible = testData.createCommunity(other);
        Community priv = testData.createCommunity(other);
        jdbc.update("UPDATE communities SET visibility = 'PRIVATE' WHERE id = ?", priv.getId());
        Community mine = testData.createCommunity(other);
        communityService.joinCommunity(mine.getPublicId(), me);
        Community banned = testData.createCommunity(other);
        communityService.joinCommunity(banned.getPublicId(), me);
        moderation.ban(banned.getPublicId(), me.getUsername(), null, other);
        Community pending = testData.createCommunity(other);
        jdbc.update("INSERT INTO community_join_requests (public_id, community_id, user_id) VALUES (gen_random_uuid(), ?, ?)",
                pending.getId(), me.getId());
        Community blockedByMe = testData.createCommunity(testData.createUser());
        UserAccount blockedOwner = ownerOf(blockedByMe);
        blocks.block(me.getId(), blockedOwner.getUsername());
        Community blockedMe = testData.createCommunity(testData.createUser());
        blocks.block(ownerOf(blockedMe).getId(), me.getUsername());
        Community suspended = testData.createCommunity(testData.createUser());
        jdbc.update("UPDATE users SET suspended_permanently = true WHERE id = ?", ownerOf(suspended).getId());
        Community temporarilySuspended = testData.createCommunity(testData.createUser());
        jdbc.update("UPDATE users SET suspended_until = now() + interval '1 day' WHERE id = ?", ownerOf(temporarilySuspended).getId());
        Community expiredSuspension = testData.createCommunity(testData.createUser());
        jdbc.update("UPDATE users SET suspended_until = now() - interval '1 day' WHERE id = ?", ownerOf(expiredSuspension).getId());
        Community deleting = testData.createCommunity(testData.createUser());
        jdbc.update("UPDATE users SET deletion_requested_at = now() WHERE id = ?", ownerOf(deleting).getId());
        // T82 (D-081): an old community with neither place nor zone; one with a place outside every zone does count
        Community withoutZone = testData.createCommunity(testData.createUser());
        jdbc.update("UPDATE communities SET zone_id = NULL, latitude = NULL, longitude = NULL, country = NULL WHERE id = ?",
                withoutZone.getId());
        Community placedWithoutZone = testData.createCommunity(testData.createUser());
        jdbc.update("UPDATE communities SET zone_id = NULL WHERE id = ?", placedWithoutZone.getId());

        List<String> slugs = slugs(all(me));

        assertThat(slugs).contains(visible.getSlug(), expiredSuspension.getSlug(), placedWithoutZone.getSlug());
        assertThat(slugs).doesNotContain(priv.getSlug(), mine.getSlug(), banned.getSlug(), pending.getSlug(),
                blockedByMe.getSlug(), blockedMe.getSlug(), suspended.getSlug(), temporarilySuspended.getSlug(), deleting.getSlug(),
                withoutZone.getSlug());
    }

    @Test
    void responseNeverCarriesRoleScoreOrInternalIds() throws Exception {
        UserAccount me = testData.createUser();
        testData.createCommunity(testData.createUser());

        JsonNode first = all(me).get(0);

        assertThat(first.get("role").isNull()).isTrue();
        assertThat(first.fieldNames()).toIterable().containsExactlyInAnyOrder(
                "id", "name", "slug", "imageUrl", "role", "memberCount", "visibility", "city", "province", "verified", "joinRequested");
    }

    // ---- order ----

    @Test
    void sameCityBeforeOtherCity_andProvinceInBetween() throws Exception {
        String city = testData.uniqueName("Ciudad");
        UserAccount me = testData.createUser();
        jdbc.update("UPDATE user_profiles SET city = ? WHERE user_id = ?", "  " + city.toUpperCase() + " ", me.getId());
        Community sameCity = testData.createCommunity(testData.createUser());
        jdbc.update("UPDATE communities SET city = ? WHERE id = ?", city, sameCity.getId());
        Community sameProvince = testData.createCommunity(testData.createUser());
        jdbc.update("UPDATE communities SET province = ? WHERE id = ?", city, sameProvince.getId());
        Community far = testData.createCommunity(testData.createUser());
        jdbc.update("UPDATE communities SET city = 'Lejos' WHERE id = ?", far.getId());

        List<String> slugs = slugs(all(me));

        assertThat(slugs.indexOf(sameCity.getSlug())).isGreaterThanOrEqualTo(0)
                .isLessThan(slugs.indexOf(sameProvince.getSlug()));
        assertThat(slugs.indexOf(sameProvince.getSlug())).isLessThan(slugs.indexOf(far.getSlug()));
    }

    @Test
    void aPlaceNearTheCentreOfHerZone_countsAsHerCity() throws Exception {
        // D-081: her zone (V48) at (30.5, -45.5); a community 8 km away with another town name, and one 60 km away
        UserAccount me = testData.createUser();
        jdbc.update("UPDATE user_profiles SET city = ?, home_lat = 30.5, home_lng = -45.5 WHERE user_id = ?",
                testData.uniqueName("Mi pueblo"), me.getId());
        Community near = testData.createCommunity(testData.createUser());
        jdbc.update("UPDATE communities SET city = 'Al lado', latitude = 30.5, longitude = -45.42 WHERE id = ?", near.getId());
        Community far = testData.createCommunity(testData.createUser());
        jdbc.update("UPDATE communities SET city = 'Lejos', latitude = 31.0, longitude = -45.8 WHERE id = ?", far.getId());

        List<String> slugs = slugs(all(me));

        assertThat(slugs.indexOf(near.getSlug())).isGreaterThanOrEqualTo(0).isLessThan(slugs.indexOf(far.getSlug()));
    }

    @Test
    void activeBeforeBigAndDead_andFollowedMembersBeforeNone() throws Exception {
        UserAccount me = testData.createUser();
        Community bigAndDead = testData.createCommunity(testData.createUser());
        jdbc.update("UPDATE communities SET member_count = 1000 WHERE id = ?", bigAndDead.getId());
        Community small = testData.createCommunity(testData.createUser());
        jdbc.update("INSERT INTO community_activity_stats (community_id, events_30d) VALUES (?, 1)", small.getId());

        Community withFriend = testData.createCommunity(testData.createUser());
        Community alone = testData.createCommunity(testData.createUser());
        UserAccount friend = testData.createUser();
        communityService.joinCommunity(withFriend.getPublicId(), friend);
        follow(me, friend);

        List<String> slugs = slugs(all(me));

        assertThat(slugs.indexOf(small.getSlug())).isGreaterThanOrEqualTo(0)
                .isLessThan(slugs.indexOf(bigAndDead.getSlug()));
        assertThat(slugs.indexOf(withFriend.getSlug())).isGreaterThanOrEqualTo(0)
                .isLessThan(slugs.indexOf(alone.getSlug()));
    }

    @Test
    void userWithoutCityNorFollows_getsSomethingReasonable() throws Exception {
        UserAccount me = testData.createUser();
        Community active = testData.createCommunity(testData.createUser());
        jdbc.update("INSERT INTO community_activity_stats (community_id, posts_7d) VALUES (?, 5)", active.getId());

        assertThat(slugs(all(me))).contains(active.getSlug());
    }

    // ---- cursor ----

    @Test
    void pagingWithTheCursor_walksTheSameOrderWithoutRepeats() throws Exception {
        UserAccount me = testData.createUser();
        for (int i = 0; i < 5; i++) {
            testData.createCommunity(testData.createUser());
        }

        List<String> whole = slugs(all(me, 30));
        List<String> paged = slugs(all(me, 2));

        assertThat(paged).doesNotHaveDuplicates().isEqualTo(whole);
        assertThat(slugs(all(me, 30))).isEqualTo(whole); // stable
    }

    @Test
    void tamperedOrForeignCursor_is400() throws Exception {
        UserAccount me = testData.createUser();
        String foreign = io.github.yagogefaell.asaltamontes.common.pagination.OpaqueCursor.encode(
                io.github.yagogefaell.asaltamontes.common.pagination.OpaqueCursor.POST, null, java.util.UUID.randomUUID());
        for (String cursor : new String[] {"nonsense", foreign}) {
            mockMvc.perform(get("/api/recommendations/communities").param("cursor", cursor).with(auth.bearer(me)))
                    .andExpect(status().isBadRequest());
        }
    }

    @Test
    void requiresSession() throws Exception {
        mockMvc.perform(get("/api/recommendations/communities")).andExpect(status().isUnauthorized());
    }

    @Test
    void limitIsClamped() throws Exception {
        UserAccount me = testData.createUser();
        JsonNode body = objectMapper.readTree(mockMvc.perform(get("/api/recommendations/communities")
                        .param("limit", "5000").with(auth.bearer(me)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertThat(body.get("items").size()).isLessThanOrEqualTo(30);
    }

    // ---- aggregates job ----

    @Test
    void job_countsKnownData_deletesZeroedRows_andIsIdempotent() throws Exception {
        UserAccount owner = testData.createUser();
        Community c = testData.createCommunity(owner);
        Community idle = testData.createCommunity(owner);
        for (int i = 0; i < 3; i++) {
            jdbc.update("INSERT INTO posts (public_id, author_id, community_id, body) VALUES (gen_random_uuid(), ?, ?, 'hola')",
                    owner.getId(), c.getId());
        }
        // a deleted post and an old one do not count
        jdbc.update("INSERT INTO posts (public_id, author_id, community_id, body, deleted_at) VALUES (gen_random_uuid(), ?, ?, 'x', now())",
                owner.getId(), c.getId());
        jdbc.update("INSERT INTO posts (public_id, author_id, community_id, body, created_at) VALUES (gen_random_uuid(), ?, ?, 'x', now() - interval '10 days')",
                owner.getId(), c.getId());
        jdbc.update("INSERT INTO events (public_id, title, type, status, starts_at, timezone, visibility, community_id, organizer_id, created_at) "
                + "VALUES (gen_random_uuid(), 'e', 'MEETUP', 'SCHEDULED', now() + interval '3 days', 'Europe/Madrid', 'COMMUNITY', ?, ?, now())",
                c.getId(), owner.getId());
        jdbc.update("INSERT INTO events (public_id, title, type, status, starts_at, timezone, visibility, community_id, organizer_id, created_at) "
                + "VALUES (gen_random_uuid(), 'c', 'MEETUP', 'CANCELLED', now() + interval '3 days', 'Europe/Madrid', 'COMMUNITY', ?, ?, now())",
                c.getId(), owner.getId());
        // Archived since T65c, but what was written in the last 30 days still counts
        var chat = testData.createArchivedCommunityChat(c);
        testData.addArchivedMessage(chat, owner, "uno");
        testData.addArchivedMessage(chat, owner, "dos");

        Instant now = Instant.now();
        job.refresh(now);
        job.refresh(now);

        assertThat(stats(c)).containsExactly(3, 1, 2);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM community_activity_stats WHERE community_id = ?", Integer.class, idle.getId()))
                .isZero();

        // a month later nothing is recent: the row goes away
        job.refresh(now.plus(40, ChronoUnit.DAYS));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM community_activity_stats WHERE community_id = ?", Integer.class, c.getId()))
                .isZero();
    }

    // ---- helpers ----

    private List<Integer> stats(Community c) {
        return jdbc.queryForObject("SELECT ARRAY[posts_7d, events_30d, messages_7d] FROM community_activity_stats WHERE community_id = ?",
                (rs, i) -> List.of((Integer[]) rs.getArray(1).getArray()), c.getId());
    }

    private UserAccount ownerOf(Community c) {
        Long id = jdbc.queryForObject("SELECT user_account_id FROM community_members WHERE community_id = ? AND role = 'OWNER'", Long.class, c.getId());
        UserAccount account = new UserAccount();
        account.setId(id);
        account.setUsername(jdbc.queryForObject("SELECT username FROM users WHERE id = ?", String.class, id));
        return account;
    }

    private void follow(UserAccount follower, UserAccount followed) {
        jdbc.update("INSERT INTO user_follow (follower_id, following_id, created_at) VALUES (?, ?, now())", follower.getId(), followed.getId());
    }

    private JsonNode page(UserAccount user, int limit, String cursor) throws Exception {
        var request = get("/api/recommendations/communities").param("limit", String.valueOf(limit)).with(auth.bearer(user));
        if (cursor != null) {
            request = request.param("cursor", cursor);
        }
        return objectMapper.readTree(mockMvc.perform(request).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }

    private List<JsonNode> all(UserAccount user) throws Exception {
        return all(user, 30);
    }

    /** Every page, following the cursor. */
    private List<JsonNode> all(UserAccount user, int limit) throws Exception {
        List<JsonNode> items = new ArrayList<>();
        String cursor = null;
        for (int guard = 0; guard < 500; guard++) {
            JsonNode page = page(user, limit, cursor);
            page.get("items").forEach(items::add);
            if (page.get("nextBefore").isNull()) {
                return items;
            }
            cursor = page.get("nextBefore").asText();
        }
        throw new AssertionError("The cursor never ends");
    }

    private List<String> slugs(List<JsonNode> items) {
        Set<String> unique = new LinkedHashSet<>();
        items.forEach(n -> unique.add(n.get("slug").asText()));
        return new ArrayList<>(unique);
    }
}
