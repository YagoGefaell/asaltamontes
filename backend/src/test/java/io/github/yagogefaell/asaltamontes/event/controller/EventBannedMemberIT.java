package io.github.yagogefaell.asaltamontes.event.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;

import io.github.yagogefaell.asaltamontes.community.domain.Community;
import io.github.yagogefaell.asaltamontes.community.service.CommunityModerationService;
import io.github.yagogefaell.asaltamontes.community.service.CommunityService;
import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;

/**
 * BUG-160 (D-078): expelled from a community, she is out of all of its content, its public events included. She cannot
 * join them (403), does not see them (404, out of the listings) and is taken out of the ones she was in. Leaving by her own
 * will is not an expulsion: the public ones stay hers.
 */
class EventBannedMemberIT extends AbstractIntegrationTest {

    // In the Southern Ocean, away from the events of the other test classes
    private static final double LAT = -62.5;
    private static final double LNG = -101.5;

    @Autowired private CommunityService communityService;
    @Autowired private CommunityModerationService moderation;
    @Autowired private JdbcTemplate jdbc;

    @Test
    void expelled_cannotJoinNorSayMaybe_toAPublicEventOfTheCommunity() throws Exception {
        UserAccount owner = testData.createUser();
        Community community = testData.createCommunity(owner);
        UserAccount expelled = member(community);
        moderation.ban(community.getPublicId(), expelled.getUsername(), "spam", owner);
        UUID id = create(owner, event(Map.of("communityId", community.getPublicId())));
        assertThat(visibilityOf(id)).isEqualTo("PUBLIC");

        mockMvc.perform(post("/api/events/" + id + "/join").with(auth.bearer(expelled)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.detail").value("No puedes apuntarte a las quedadas de esta comunidad"));
        mockMvc.perform(post("/api/events/" + id + "/maybe").with(auth.bearer(expelled)))
                .andExpect(status().isForbidden());
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM event_attendees a JOIN events e ON e.id = a.event_id
                WHERE e.public_id = ? AND a.user_id = ?""", Integer.class, id, expelled.getId())).isZero();

        // Anybody else still joins it: it is public
        mockMvc.perform(post("/api/events/" + id + "/join").with(auth.bearer(testData.createUser())))
                .andExpect(status().isOk());
    }

    @Test
    void expelled_doesNotSeeThePublicEventsOfTheCommunity_anywhere() throws Exception {
        UserAccount owner = testData.createUser();
        Community community = testData.createCommunity(owner);
        UserAccount expelled = member(community);
        moderation.ban(community.getPublicId(), expelled.getUsername(), "spam", owner);
        jdbc.update("UPDATE user_profiles SET city = 'Zona', home_lat = ?, home_lng = ? WHERE user_id = ?",
                LAT, LNG, expelled.getId());
        UUID id = create(owner, event(Map.of("communityId", community.getPublicId())));
        String title = titleOf(id);

        mockMvc.perform(get("/api/events/" + id).with(auth.bearer(expelled))).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/events/" + id + ".ics").with(auth.bearer(expelled))).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/events/" + id + "/attendees").with(auth.bearer(expelled))).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/events").param("q", title).with(auth.bearer(expelled)))
                .andExpect(jsonPath("$.content.length()").value(0));
        mockMvc.perform(get("/api/events").with(auth.bearer(expelled)).param("q", title)
                        .param("minLat", String.valueOf(LAT - 1)).param("maxLat", String.valueOf(LAT + 1))
                        .param("minLng", String.valueOf(LNG - 1)).param("maxLng", String.valueOf(LNG + 1)))
                .andExpect(jsonPath("$.content.length()").value(0));
        mockMvc.perform(get("/api/communities/" + community.getSlug() + "/events").with(auth.bearer(expelled)))
                .andExpect(jsonPath("$.content.length()").value(0));
        mockMvc.perform(get("/api/users/" + owner.getUsername() + "/events").with(auth.bearer(expelled)))
                .andExpect(jsonPath("$.content.length()").value(0));
        mockMvc.perform(get("/api/events/upcoming-near").with(auth.bearer(expelled)))
                .andExpect(jsonPath("$.events[*].title").value(not(hasItem(title))));

        // The rest still see it, near them too
        UserAccount other = testData.createUser();
        jdbc.update("UPDATE user_profiles SET city = 'Zona', home_lat = ?, home_lng = ? WHERE user_id = ?",
                LAT, LNG, other.getId());
        mockMvc.perform(get("/api/events/" + id).with(auth.bearer(other))).andExpect(status().isOk());
        mockMvc.perform(get("/api/events").param("q", title).with(auth.bearer(other)))
                .andExpect(jsonPath("$.content.length()").value(1));
        mockMvc.perform(get("/api/events/upcoming-near").with(auth.bearer(other)))
                .andExpect(jsonPath("$.events[*].title").value(hasItem(title)));
    }

    @Test
    void onTheExpulsion_sheLosesHerPlaceInThePublicEvents_andTheirChat_andTheWaitlistMovesUp() throws Exception {
        UserAccount owner = testData.createUser();
        Community community = testData.createCommunity(owner);
        UserAccount expelled = member(community);
        UserAccount waiting = testData.createUser();
        UUID id = create(owner, event(Map.of("communityId", community.getPublicId(), "capacity", 2)));
        mockMvc.perform(post("/api/events/" + id + "/join").with(auth.bearer(expelled)))
                .andExpect(jsonPath("$.myStatus").value("GOING"));
        mockMvc.perform(post("/api/events/" + id + "/join").with(auth.bearer(waiting)))
                .andExpect(jsonPath("$.myStatus").value("WAITLIST"));
        mockMvc.perform(get("/api/events/" + id + "/chat").with(auth.bearer(expelled))).andExpect(status().isOk());

        moderation.ban(community.getPublicId(), expelled.getUsername(), "spam", owner);

        assertThat(statusOf(id, expelled)).isEqualTo("CANCELLED");
        assertThat(statusOf(id, waiting)).isEqualTo("GOING");
        mockMvc.perform(get("/api/events/" + id + "/chat").with(auth.bearer(expelled))).andExpect(status().isNotFound());
        assertThat(chatParticipations(id, expelled)).isZero();
    }

    @Test
    void anExpelledCaptain_isTakenOutOfTheEventSignedByTheCommunity_whichStays() throws Exception {
        UserAccount owner = testData.createUser();
        Community community = testData.createCommunity(owner);
        UserAccount captain = member(community);
        jdbc.update("UPDATE community_members SET role = 'MODERATOR' WHERE user_account_id = ?", captain.getId());
        UUID signed = create(captain, event(Map.of("communityId", community.getPublicId(), "hostedByCommunity", true)));
        mockMvc.perform(post("/api/events/" + signed + "/join").with(auth.bearer(testData.createUser())))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/events/" + signed + "/chat").with(auth.bearer(captain))).andExpect(status().isOk());

        moderation.ban(community.getPublicId(), captain.getUsername(), "spam", owner);

        assertThat(jdbc.queryForObject("SELECT status FROM events WHERE public_id = ?", String.class, signed))
                .isEqualTo("SCHEDULED");
        assertThat(statusOf(signed, captain)).isEqualTo("CANCELLED");
        assertThat(chatParticipations(signed, captain)).isZero();
        mockMvc.perform(get("/api/events/" + signed).with(auth.bearer(owner)))
                .andExpect(jsonPath("$.attendeeCount").value(1));
    }

    @Test
    void onTheExpulsion_sheLeavesTheChatOfAnEventAlreadyHeld_butHerAttendanceStays() throws Exception {
        UserAccount owner = testData.createUser();
        Community community = testData.createCommunity(owner);
        UserAccount expelled = member(community);
        UUID held = create(owner, event(Map.of("communityId", community.getPublicId())));
        mockMvc.perform(post("/api/events/" + held + "/join").with(auth.bearer(expelled))).andExpect(status().isOk());
        mockMvc.perform(get("/api/events/" + held + "/chat").with(auth.bearer(expelled))).andExpect(status().isOk());
        // Ended yesterday: its chat can still be read for a week
        jdbc.update("UPDATE events SET starts_at = now() - interval '2 days', ends_at = now() - interval '1 day' WHERE public_id = ?", held);

        moderation.ban(community.getPublicId(), expelled.getUsername(), "spam", owner);

        assertThat(statusOf(held, expelled)).isEqualTo("GOING");
        assertThat(chatParticipations(held, expelled)).isZero();
    }

    @Test
    void leavingTheCommunity_isNotAnExpulsion_herPlaceInAPublicEventStays() throws Exception {
        UserAccount owner = testData.createUser();
        Community community = testData.createCommunity(owner);
        UserAccount leaving = member(community);
        UUID id = create(owner, event(Map.of("communityId", community.getPublicId())));
        mockMvc.perform(post("/api/events/" + id + "/join").with(auth.bearer(leaving))).andExpect(status().isOk());

        communityService.leaveCommunity(community.getPublicId(), leaving);

        assertThat(statusOf(id, leaving)).isEqualTo("GOING");
        mockMvc.perform(get("/api/events/" + id).with(auth.bearer(leaving))).andExpect(status().isOk());
    }

    @Test
    void expelled_doesNotSeeTheWallOfTheCommunity_norItsPostsInExplore() throws Exception {
        UserAccount owner = testData.createUser();
        Community community = testData.createCommunity(owner);
        UserAccount expelled = member(community);
        String text = testData.uniqueName("En el muro");
        String postId = objectMapper.readTree(mockMvc.perform(post("/api/posts").with(auth.bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("communitySlug", community.getSlug(), "body", text))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asText();

        moderation.ban(community.getPublicId(), expelled.getUsername(), "spam", owner);

        mockMvc.perform(get("/api/communities/" + community.getSlug() + "/posts").with(auth.bearer(expelled)))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/posts/" + postId).with(auth.bearer(expelled))).andExpect(status().isNotFound());
        String explore = mockMvc.perform(get("/api/explore/posts").with(auth.bearer(expelled)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(explore).doesNotContain(postId);
    }

    // ---------------------------------------------------------------- helpers

    private UserAccount member(Community community) {
        UserAccount user = testData.createUser();
        communityService.joinCommunity(community.getPublicId(), user);
        return user;
    }

    private Map<String, Object> event(Map<String, Object> extra) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("title", testData.uniqueName("Expulsada"));
        body.put("type", "MEETUP");
        body.put("timezone", "Europe/Madrid");
        body.put("startsAt", Instant.now().plus(Duration.ofDays(2)).truncatedTo(ChronoUnit.SECONDS).toString());
        body.put("meetingPointName", "Playa");
        body.put("latitude", LAT);
        body.put("longitude", LNG);
        body.put("distanceKm", 8);
        body.put("level", "ALL");
        body.put("terrain", "MIXED");
        body.putAll(extra);
        return body;
    }

    private UUID create(UserAccount user, Map<String, Object> body) throws Exception {
        String response = mockMvc.perform(post("/api/events").with(auth.bearer(user))
                        .contentType(MediaType.APPLICATION_JSON).content(json(io.github.yagogefaell.asaltamontes.support.TestDataFactory.publishable(body))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return UUID.fromString(objectMapper.readTree(response).get("id").asText());
    }

    private String visibilityOf(UUID id) {
        return jdbc.queryForObject("SELECT visibility FROM events WHERE public_id = ?", String.class, id);
    }

    private String titleOf(UUID id) {
        return jdbc.queryForObject("SELECT title FROM events WHERE public_id = ?", String.class, id);
    }

    private int chatParticipations(UUID id, UserAccount user) {
        return jdbc.queryForObject("""
                SELECT count(*) FROM conversation_participants p
                JOIN conversations c ON c.id = p.conversation_id AND c.managed_by = 'EVENT'
                JOIN events e ON e.id = c.managed_ref_id
                WHERE e.public_id = ? AND p.user_id = ?""", Integer.class, id, user.getId());
    }

    private String statusOf(UUID id, UserAccount user) {
        return jdbc.queryForObject("""
                SELECT a.status FROM event_attendees a JOIN events e ON e.id = a.event_id
                WHERE e.public_id = ? AND a.user_id = ?""", String.class, id, user.getId());
    }
}
