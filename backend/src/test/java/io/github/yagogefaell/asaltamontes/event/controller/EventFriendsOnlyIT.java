package io.github.yagogefaell.asaltamontes.event.controller;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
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
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;

import io.github.yagogefaell.asaltamontes.community.domain.Community;
import io.github.yagogefaell.asaltamontes.community.service.CommunityService;
import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import io.github.yagogefaell.asaltamontes.user.service.BlockService;
import io.github.yagogefaell.asaltamontes.user.service.FollowService;

/**
 * T72 (D-059): a «Solo amigas» event is seen by its organizer, her friends (they follow each other; a pending request
 * does not count) and whoever is already in it, in every way an event comes out: detail, .ics, search and lists, the
 * organizer's profile, «Próximas cerca de ti», joining and the chat.
 */
class EventFriendsOnlyIT extends AbstractIntegrationTest {

    @Autowired private FollowService followService;
    @Autowired private BlockService blockService;
    @Autowired private CommunityService communityService;
    @Autowired private JdbcTemplate jdbc;

    @Test
    void theOrganizerAndHerFriends_seeIt_everywhere() throws Exception {
        UserAccount org = testData.createUser();
        UserAccount friend = testData.createUser();
        befriend(org, friend);
        String title = testData.uniqueName("Rodaje de amigas");
        UUID id = create(org, friendsOnly(title));

        sees(org, id, title);
        sees(friend, id, title);
        mockMvc.perform(get("/api/events/" + id).with(auth.bearer(friend)))
                .andExpect(jsonPath("$.visibility").value("FRIENDS"))
                .andExpect(jsonPath("$.latitude").value(42.88));
        mockMvc.perform(post("/api/events/" + id + "/join").with(auth.bearer(friend))).andExpect(status().isOk());
        mockMvc.perform(get("/api/events/" + id + "/chat").with(auth.bearer(friend))).andExpect(status().isOk());
    }

    @Test
    void aStranger_andOneWayFollows_doNotSeeIt() throws Exception {
        UserAccount org = testData.createUser();
        String title = testData.uniqueName("Solo amigas");
        UUID id = create(org, friendsOnly(title));

        UserAccount stranger = testData.createUser();
        UserAccount followsHer = testData.createUser();
        followService.followUser(followsHer.getId(), org.getUsername());
        UserAccount sheFollows = testData.createUser();
        followService.followUser(org.getId(), sheFollows.getUsername());

        for (UserAccount viewer : new UserAccount[] {stranger, followsHer, sheFollows}) {
            doesNotSee(viewer, id, title);
            mockMvc.perform(get("/api/events/" + id + "/attendees").param("status", "MAYBE").with(auth.bearer(viewer)))
                    .andExpect(status().isNotFound());
            mockMvc.perform(post("/api/reports").with(auth.bearer(viewer)).contentType(MediaType.APPLICATION_JSON)
                    .content(json(Map.of("targetType", "EVENT", "target", id.toString(), "reason", "SPAM"))))
                    .andExpect(status().isNotFound());
            edit(viewer, id, Map.of("visibility", "PUBLIC")).andExpect(status().isNotFound());
            mockMvc.perform(post("/api/events/" + id + "/join").with(auth.bearer(viewer))).andExpect(status().isNotFound());
            mockMvc.perform(post("/api/events/" + id + "/maybe").with(auth.bearer(viewer))).andExpect(status().isNotFound());
            mockMvc.perform(get("/api/events/" + id + "/chat").with(auth.bearer(viewer))).andExpect(status().isNotFound());
        }
    }

    @Test
    void aPendingRequest_doesNotCount() throws Exception {
        UserAccount org = testData.createPrivateUser();
        UserAccount viewer = testData.createUser();
        followService.followUser(org.getId(), viewer.getUsername());
        followService.followUser(viewer.getId(), org.getUsername()); // a request: her profile is private
        String title = testData.uniqueName("Pendiente");
        UUID id = create(org, friendsOnly(title));

        doesNotSee(viewer, id, title);
        followService.approveRequest(org.getId(), viewer.getUsername());
        sees(viewer, id, title);
    }

    @Test
    void whoIsInside_keepsSeeingIt_afterUnfollowing() throws Exception {
        UserAccount org = testData.createUser();
        UserAccount friend = testData.createUser();
        befriend(org, friend);
        String title = testData.uniqueName("Sigue dentro");
        UUID id = create(org, friendsOnly(title));
        mockMvc.perform(post("/api/events/" + id + "/join").with(auth.bearer(friend))).andExpect(status().isOk());

        followService.unfollowUser(friend.getId(), org.getUsername());
        sees(friend, id, title);

        // Once she leaves, she is no longer a friend nor inside
        mockMvc.perform(post("/api/events/" + id + "/leave").with(auth.bearer(friend))).andExpect(status().isOk());
        doesNotSee(friend, id, title);
    }

    @Test
    void aFriendsOnlyDraft_isOnlyForItsOrganizer_notForHerFriends() throws Exception {
        UserAccount org = testData.createUser();
        UserAccount friend = testData.createUser();
        befriend(org, friend);
        Map<String, Object> body = friendsOnly(testData.uniqueName("Borrador de amigas"));
        body.put("publish", false);
        UUID id = create(org, body);

        mockMvc.perform(get("/api/events/" + id).with(auth.bearer(org))).andExpect(status().isOk());
        mockMvc.perform(get("/api/events/" + id).with(auth.bearer(friend))).andExpect(status().isNotFound());
    }

    @Test
    void aFriendOfHers_cannotChangeWhoSeesIt() throws Exception {
        UserAccount org = testData.createUser();
        UserAccount friend = testData.createUser();
        befriend(org, friend);
        UUID id = create(org, friendsOnly(testData.uniqueName("Ajena")));

        edit(friend, id, Map.of("visibility", "PUBLIC")).andExpect(status().isForbidden());
    }

    @Test
    void aBlock_hidesIt_fromAFriend() throws Exception {
        UserAccount org = testData.createUser();
        UserAccount friend = testData.createUser();
        befriend(org, friend);
        String title = testData.uniqueName("Bloqueo");
        UUID id = create(org, friendsOnly(title));

        blockService.block(org.getId(), friend.getUsername());
        doesNotSee(friend, id, title);
    }

    @Test
    void theOrganizersProfile_listsIt_onlyForHerFriends() throws Exception {
        UserAccount org = testData.createUser();
        UserAccount friend = testData.createUser();
        befriend(org, friend);
        UserAccount stranger = testData.createUser();
        String title = testData.uniqueName("En su perfil");
        create(org, friendsOnly(title));

        mockMvc.perform(get("/api/users/" + org.getUsername() + "/events").with(auth.bearer(friend)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].title").value(hasItem(title)));
        mockMvc.perform(get("/api/users/" + org.getUsername() + "/events").with(auth.bearer(stranger)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].title").value(not(hasItem(title))));
    }

    @Test
    void withACommunity_itCannotBeFriendsOnly() throws Exception {
        UserAccount org = testData.createUser();
        Community community = testData.createCommunity(org);
        Map<String, Object> body = friendsOnly(testData.uniqueName("Con comunidad"));
        body.put("communityId", community.getPublicId());

        mockMvc.perform(post("/api/events").with(auth.bearer(org)).contentType(MediaType.APPLICATION_JSON).content(json(body)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void aPersonalEvent_goesBetweenEveryoneAndFriends_butACommunityOneDoesNot() throws Exception {
        UserAccount org = testData.createUser();
        UserAccount stranger = testData.createUser();
        String title = testData.uniqueName("Cambia");
        UUID id = create(org, friendsOnly(title));

        edit(org, id, Map.of("visibility", "PUBLIC")).andExpect(status().isOk())
                .andExpect(jsonPath("$.visibility").value("PUBLIC"));
        mockMvc.perform(get("/api/events/" + id).with(auth.bearer(stranger))).andExpect(status().isOk());
        edit(org, id, Map.of("visibility", "FRIENDS")).andExpect(status().isOk());
        doesNotSee(stranger, id, title);
        edit(org, id, Map.of("visibility", "COMMUNITY")).andExpect(status().isBadRequest());
        Map<String, Object> clear = new LinkedHashMap<>();
        clear.put("visibility", null);
        edit(org, id, clear).andExpect(status().isBadRequest());

        Community community = testData.createCommunity(org);
        UUID inCommunity = create(org, inCommunity(event(testData.uniqueName("De comunidad")), community));
        edit(org, inCommunity, Map.of("visibility", "FRIENDS")).andExpect(status().isBadRequest());
        edit(org, inCommunity, Map.of("visibility", "PUBLIC")).andExpect(status().isBadRequest());
        edit(org, inCommunity, Map.of("visibility", "COMMUNITY")).andExpect(status().isOk());
    }

    @Test
    void aMemberOfHerCommunity_doesNotSeeIt_forThat() throws Exception {
        UserAccount org = testData.createUser();
        Community community = testData.createCommunity(org);
        UserAccount member = testData.createUser();
        communityService.joinCommunity(community.getPublicId(), member);
        String title = testData.uniqueName("No es de la comunidad");
        UUID id = create(org, friendsOnly(title));

        doesNotSee(member, id, title);
    }

    @Test
    void theSchema_refusesFriendsWithACommunity_andAcceptsIt_without() {
        UserAccount org = testData.createUser();
        Community community = testData.createCommunity(org);
        Long communityId = jdbc.queryForObject("SELECT id FROM communities WHERE public_id = ?", Long.class,
                community.getPublicId());
        assertThatThrownBy(() -> insertEvent(org, "FRIENDS", communityId))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> insertEvent(org, "COMMUNITY", null))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> insertEvent(org, "SECRET", null))
                .isInstanceOf(DataIntegrityViolationException.class);
        insertEvent(org, "FRIENDS", null);
        insertEvent(org, "PUBLIC", communityId);
    }

    private void insertEvent(UserAccount org, String visibility, Long communityId) {
        jdbc.update("""
                INSERT INTO events (public_id, title, type, starts_at, timezone, organizer_id, community_id, visibility,
                                    status, attendee_count, created_at, updated_at)
                VALUES (gen_random_uuid(), 'x', 'MEETUP', now() + interval '1 day', 'Europe/Madrid', ?, ?, ?,
                        'SCHEDULED', 0, now(), now())
                """, org.getId(), communityId, visibility);
    }

    private void befriend(UserAccount a, UserAccount b) {
        followService.followUser(a.getId(), b.getUsername());
        followService.followUser(b.getId(), a.getUsername());
    }

    /** Detail, .ics, the search and «Próximas cerca de ti» (no zone needed: like her communities, any distance). */
    private void sees(UserAccount viewer, UUID id, String title) throws Exception {
        mockMvc.perform(get("/api/events/" + id).with(auth.bearer(viewer))).andExpect(status().isOk());
        mockMvc.perform(get("/api/events/" + id + ".ics").with(auth.bearer(viewer))).andExpect(status().isOk());
        mockMvc.perform(get("/api/events").param("q", title).with(auth.bearer(viewer)))
                .andExpect(jsonPath("$.content[*].title").value(hasItem(title)));
        mockMvc.perform(get("/api/events/upcoming-near").with(auth.bearer(viewer)))
                .andExpect(jsonPath("$.events[*].title").value(hasItem(title)));
    }

    private void doesNotSee(UserAccount viewer, UUID id, String title) throws Exception {
        mockMvc.perform(get("/api/events/" + id).with(auth.bearer(viewer))).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/events/" + id + ".ics").with(auth.bearer(viewer))).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/events").param("q", title).with(auth.bearer(viewer)))
                .andExpect(jsonPath("$.content[*].title").value(not(hasItem(title))));
        mockMvc.perform(get("/api/events/upcoming-near").with(auth.bearer(viewer)))
                .andExpect(jsonPath("$.events[*].title").value(not(hasItem(title))));
    }

    private static Map<String, Object> event(String title) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("title", title);
        body.put("type", "MEETUP");
        body.put("timezone", "Europe/Madrid");
        body.put("startsAt", Instant.now().plus(Duration.ofDays(2)).truncatedTo(ChronoUnit.SECONDS).toString());
        body.put("meetingPointName", "Alameda");
        body.put("latitude", 42.88);
        body.put("longitude", -8.54);
        body.put("distanceKm", 8);
        body.put("level", "ALL");
        body.put("terrain", "MIXED");
        body.put("publish", true);
        return body;
    }

    private static Map<String, Object> friendsOnly(String title) {
        Map<String, Object> body = event(title);
        body.put("visibility", "FRIENDS");
        return body;
    }

    private static Map<String, Object> inCommunity(Map<String, Object> body, Community community) {
        body.put("communityId", community.getPublicId());
        body.put("visibility", "COMMUNITY");
        return body;
    }

    private UUID create(UserAccount user, Map<String, Object> body) throws Exception {
        String response = mockMvc.perform(post("/api/events").with(auth.bearer(user))
                        .contentType(MediaType.APPLICATION_JSON).content(json(body)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return UUID.fromString(objectMapper.readTree(response).get("id").asText());
    }

    private ResultActions edit(UserAccount user, UUID id, Map<String, Object> changes) throws Exception {
        return mockMvc.perform(patch("/api/events/" + id).with(auth.bearer(user))
                .contentType(MediaType.APPLICATION_JSON).content(json(changes)));
    }
}
