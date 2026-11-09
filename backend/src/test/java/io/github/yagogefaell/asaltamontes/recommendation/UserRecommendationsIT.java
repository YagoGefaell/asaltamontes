package io.github.yagogefaell.asaltamontes.recommendation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import com.fasterxml.jackson.databind.JsonNode;

import io.github.yagogefaell.asaltamontes.auth.service.VerificationProperties;
import io.github.yagogefaell.asaltamontes.community.domain.Community;
import io.github.yagogefaell.asaltamontes.community.service.CommunityService;
import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import io.github.yagogefaell.asaltamontes.user.service.BlockService;

/** T32b: GET /api/recommendations/users (visibility rules, order, cursor). Shares the Spring context of the other ITs. */
class UserRecommendationsIT extends AbstractIntegrationTest {

    @Autowired private JdbcTemplate jdbc;
    @Autowired private CommunityService communityService;
    @Autowired private BlockService blocks;
    @Autowired private VerificationProperties verification;
    @Autowired private ScoreCursorCodec cursors;

    // ---- visibility ----

    @Test
    void neverRecommendsWhoSheCannotOrShouldNotFollow() throws Exception {
        UserAccount me = testData.createUser();
        UserAccount friend = testData.createUser();
        follow(me, friend);

        UserAccount visible = fofOf(friend);
        UserAccount privateProfile = fofOfPrivate(friend);
        UserAccount followed = fofOf(friend);
        follow(me, followed);
        UserAccount requested = fofOf(friend);
        jdbc.update("INSERT INTO follow_requests (follower_id, followed_id) VALUES (?, ?)", me.getId(), requested.getId());
        UserAccount blockedByMe = fofOf(friend);
        blocks.block(me.getId(), blockedByMe.getUsername());
        UserAccount blockedMe = fofOf(friend);
        blocks.block(blockedMe.getId(), me.getUsername());
        UserAccount suspended = fofOf(friend);
        jdbc.update("UPDATE users SET suspended_permanently = true WHERE id = ?", suspended.getId());
        UserAccount suspendedUntil = fofOf(friend);
        jdbc.update("UPDATE users SET suspended_until = now() + interval '1 day' WHERE id = ?", suspendedUntil.getId());
        UserAccount suspensionOver = fofOf(friend);
        jdbc.update("UPDATE users SET suspended_until = now() - interval '1 day' WHERE id = ?", suspensionOver.getId());
        UserAccount deleting = fofOf(friend);
        jdbc.update("UPDATE users SET deletion_requested_at = now() WHERE id = ?", deleting.getId());
        UserAccount purged = fofOf(friend);
        jdbc.update("UPDATE users SET deleted_at = now() WHERE id = ?", purged.getId());

        List<String> names = usernames(all(me, 30));

        assertThat(names).contains(visible.getUsername(), privateProfile.getUsername(), suspensionOver.getUsername());
        assertThat(names).doesNotContain(me.getUsername(), friend.getUsername(), followed.getUsername(),
                requested.getUsername(), blockedByMe.getUsername(), blockedMe.getUsername(), suspended.getUsername(),
                suspendedUntil.getUsername(), deleting.getUsername(), purged.getUsername());
    }

    @Test
    void unverifiedAccountsAreLeftOut_onlyWhenVerificationIsEnforced() throws Exception {
        UserAccount me = testData.createUser();
        UserAccount friend = testData.createUser();
        follow(me, friend);
        UserAccount unverified = fofOf(friend);
        jdbc.update("UPDATE users SET is_verified = false WHERE id = ?", unverified.getId());

        assertThat(usernames(all(me, 30))).contains(unverified.getUsername());
        verification.setEnforce(true);
        try {
            assertThat(usernames(all(me, 30))).doesNotContain(unverified.getUsername());
        } finally {
            verification.setEnforce(false);
        }
    }

    @Test
    void privateProfileComesOnlyAsACard() throws Exception {
        UserAccount me = testData.createUser();
        UserAccount friend = testData.createUser();
        follow(me, friend);
        UserAccount priv = fofOfPrivate(friend);

        JsonNode card = all(me, 30).stream()
                .filter(n -> n.get("username").asText().equals(priv.getUsername())).findFirst().orElseThrow();

        assertThat(card.fieldNames()).toIterable()
                .containsExactlyInAnyOrder("username", "fullName", "profilePictureUrl", "isFollowing", "isFollowRequested", "isPrivate");
        assertThat(card.get("isFollowing").asBoolean()).isFalse();
        // BUG-102: the card says it is private, so the button asks to follow instead of following
        assertThat(card.get("isPrivate").asBoolean()).isTrue();
        assertThat(card.get("isFollowRequested").asBoolean()).isFalse();
    }

    // ---- order ----

    @Test
    void moreWeightFirst_cityThenCircleThenSharedCommunity() throws Exception {
        String city = testData.uniqueName("Ciudad");
        UserAccount me = testData.createUser();
        jdbc.update("UPDATE user_profiles SET city = ? WHERE user_id = ?", city, me.getId());
        UserAccount friendA = testData.createUser();
        UserAccount friendB = testData.createUser();
        follow(me, friendA);
        follow(me, friendB);

        UserAccount both = testData.createUser();
        follow(friendA, both);
        follow(friendB, both);
        UserAccount one = testData.createUser();
        follow(friendA, one);
        UserAccount mate = testData.createUser();
        Community community = testData.createCommunity(testData.createUser());
        communityService.joinCommunity(community.getPublicId(), me);
        communityService.joinCommunity(community.getPublicId(), mate);
        UserAccount neighbour = testData.createUser();
        // ".toUpperCase()" and spaces: the comparison is not picky
        jdbc.update("UPDATE user_profiles SET city = ? WHERE user_id = ?", "  " + city.toUpperCase() + " ", neighbour.getId());
        UserAccount stranger = testData.createUser();
        jdbc.update("UPDATE user_profiles SET followers_count = 0 WHERE user_id IN (?, ?, ?, ?)",
                both.getId(), one.getId(), mate.getId(), neighbour.getId());

        List<String> names = usernames(all(me, 30));

        // default weights (T32f): city 10 > two followed-by-followed 8 > one shared community 5 > one followed-by-followed 4
        List<String> expected = List.of(neighbour.getUsername(), both.getUsername(), mate.getUsername(), one.getUsername());
        assertThat(names.stream().filter(expected::contains).toList()).isEqualTo(expected);
        if (names.contains(stranger.getUsername())) {
            assertThat(names.indexOf(one.getUsername())).isLessThan(names.indexOf(stranger.getUsername()));
        }
    }

    @Test
    void sameLevelAndMoreFollowers_breakTies() throws Exception {
        UserAccount me = testData.createUser();
        UserAccount friend = testData.createUser();
        follow(me, friend);
        jdbc.update("UPDATE user_profiles SET running_level = 'EXPERT' WHERE user_id = ?", me.getId());
        UserAccount sameLevel = fofOf(friend);
        UserAccount otherLevel = fofOf(friend);
        jdbc.update("UPDATE user_profiles SET running_level = 'EXPERT', followers_count = 0 WHERE user_id = ?", sameLevel.getId());
        jdbc.update("UPDATE user_profiles SET running_level = 'BEGINNER', followers_count = 0 WHERE user_id = ?", otherLevel.getId());
        UserAccount popular = fofOf(friend);
        jdbc.update("UPDATE user_profiles SET running_level = 'BEGINNER', followers_count = 500000 WHERE user_id = ?", popular.getId());

        List<String> names = usernames(all(me, 30));

        // level is worth 10, a very popular user is worth at most 10 and ties go to the level only if equal: just check both beat the plain one
        assertThat(names.indexOf(sameLevel.getUsername())).isLessThan(names.indexOf(otherLevel.getUsername()));
        assertThat(names.indexOf(popular.getUsername())).isLessThan(names.indexOf(otherLevel.getUsername()));
    }

    @Test
    void userWithoutCityNorFollows_getsSomethingAndNot500() throws Exception {
        UserAccount me = testData.createUser();
        UserAccount popular = testData.createUser();
        jdbc.update("UPDATE user_profiles SET followers_count = 2000000000 WHERE user_id = ?", popular.getId());

        assertThat(usernames(all(me, 30))).contains(popular.getUsername());
    }

    // ---- cursor ----

    @Test
    void pagingWithTheCursor_walksTheSameOrderWithoutRepeats() throws Exception {
        UserAccount me = testData.createUser();
        UserAccount friend = testData.createUser();
        follow(me, friend);
        for (int i = 0; i < 5; i++) {
            fofOf(friend);
        }

        List<String> whole = usernames(all(me, 30));
        List<String> paged = usernames(all(me, 2));

        assertThat(paged).doesNotHaveDuplicates().isEqualTo(whole);
        assertThat(usernames(all(me, 30))).isEqualTo(whole); // stable
    }

    @Test
    void cursorIsOpaque_doesNotRevealTheScoreOrTheKind() throws Exception {
        UserAccount me = testData.createUser();
        UserAccount friend = testData.createUser();
        follow(me, friend);
        for (int i = 0; i < 3; i++) {
            fofOf(friend);
        }

        JsonNode first = page(me, 1, null);
        String cursor = first.get("nextBefore").asText();
        String lastUsername = first.get("items").get(0).get("username").asText();
        String decoded = new String(java.util.Base64.getUrlDecoder().decode(cursor), java.nio.charset.StandardCharsets.ISO_8859_1);

        assertThat(decoded).doesNotContain(lastUsername).doesNotStartWith(ScoreCursor.USER + "|");
        // flipping one character breaks the authentication tag
        String tampered = (cursor.charAt(5) == 'A' ? "B" : "A");
        tampered = cursor.substring(0, 5) + tampered + cursor.substring(6);
        mockMvc.perform(get("/api/recommendations/users").param("cursor", tampered).with(auth.bearer(me)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void tamperedOrForeignCursor_is400() throws Exception {
        UserAccount me = testData.createUser();
        String communityCursor = cursors.encode(ScoreCursor.COMMUNITY, 10, java.util.UUID.randomUUID());
        for (String cursor : new String[] {"nonsense", communityCursor, cursors.encode(ScoreCursor.USER, -1, "ana"),
                cursors.encode(ScoreCursor.USER, 5, "") }) {
            mockMvc.perform(get("/api/recommendations/users").param("cursor", cursor).with(auth.bearer(me)))
                    .andExpect(status().isBadRequest());
        }
    }

    @Test
    void requiresSession() throws Exception {
        mockMvc.perform(get("/api/recommendations/users")).andExpect(status().isUnauthorized());
    }

    @Test
    void limitIsClamped() throws Exception {
        UserAccount me = testData.createUser();
        assertThat(page(me, 5000, null).get("items").size()).isLessThanOrEqualTo(30);
    }

    // ---- helpers ----

    /** A public user followed by {@code friend} (so a friend of a friend of the asker). */
    private UserAccount fofOf(UserAccount friend) {
        UserAccount user = testData.createUser();
        follow(friend, user);
        return user;
    }

    private UserAccount fofOfPrivate(UserAccount friend) {
        UserAccount user = testData.createPrivateUser();
        follow(friend, user);
        return user;
    }

    private void follow(UserAccount follower, UserAccount followed) {
        jdbc.update("INSERT INTO user_follow (follower_id, following_id, created_at) VALUES (?, ?, now())",
                follower.getId(), followed.getId());
    }

    private JsonNode page(UserAccount user, int limit, String cursor) throws Exception {
        var request = get("/api/recommendations/users").param("limit", String.valueOf(limit)).with(auth.bearer(user));
        if (cursor != null) {
            request = request.param("cursor", cursor);
        }
        return objectMapper.readTree(mockMvc.perform(request).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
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

    private List<String> usernames(List<JsonNode> items) {
        Set<String> unique = new LinkedHashSet<>();
        items.forEach(n -> unique.add(n.get("username").asText()));
        return new ArrayList<>(unique);
    }
}
