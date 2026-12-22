package io.github.yagogefaell.asaltamontes.event.controller;

import static org.assertj.core.api.Assertions.assertThat;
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
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;

import io.github.yagogefaell.asaltamontes.community.domain.Community;
import io.github.yagogefaell.asaltamontes.community.domain.CommunityRole;
import io.github.yagogefaell.asaltamontes.community.service.CommunityModerationService;
import io.github.yagogefaell.asaltamontes.community.service.CommunityService;
import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import io.github.yagogefaell.asaltamontes.user.service.FollowService;

/**
 * T94 (D-075): who sees the events is a setting of the community (its events) or of the user (her personal ones), not
 * a choice of each event. A new event takes it; changing it moves the future events already created; whoever is in one
 * keeps seeing it.
 */
class EventVisibilitySettingIT extends AbstractIntegrationTest {

    @Autowired private CommunityService communityService;
    @Autowired private FollowService followService;
    @Autowired private CommunityModerationService moderation;
    @Autowired private JdbcTemplate jdbc;

    @Test
    void herSetting_decidesWhoSeesHerPersonalEvents_andTheCommunityOnes_followTheCommunity() throws Exception {
        UserAccount ana = testData.createUser();
        Community community = testData.createCommunity(ana);
        mockMvc.perform(get("/api/users/me").with(auth.bearer(ana))).andExpect(jsonPath("$.eventVisibility").value("PUBLIC"));

        mine(ana, Map.of("eventVisibility", "FRIENDS")).andExpect(status().isOk())
                .andExpect(jsonPath("$.eventVisibility").value("FRIENDS"));

        // An old client still sends PUBLIC: the setting wins, it never widens it
        assertThat(visibilityOf(create(ana, event(Map.of())))).isEqualTo("FRIENDS");
        assertThat(visibilityOf(create(ana, event(Map.of("visibility", "PUBLIC"))))).isEqualTo("FRIENDS");
        assertThat(visibilityOf(create(ana, event(Map.of("communityId", community.getPublicId()))))).isEqualTo("PUBLIC");
    }

    @Test
    void changingHerSetting_movesHerFutureEvents_notThePastNorTheCancelledNorTheCommunityOnes() throws Exception {
        UserAccount ana = testData.createUser();
        Community community = testData.createCommunity(ana);
        UUID future = create(ana, event(Map.of()));
        UUID draft = create(ana, event(Map.of("publish", false)));
        UUID cancelled = create(ana, event(Map.of()));
        mockMvc.perform(post("/api/events/" + cancelled + "/cancel").with(auth.bearer(ana))).andExpect(status().isOk());
        UUID started = create(ana, event(Map.of()));
        jdbc.update("UPDATE events SET starts_at = now() - interval '1 hour' WHERE public_id = ?", started);
        UUID ofCommunity = create(ana, event(Map.of("communityId", community.getPublicId())));

        mine(ana, Map.of("eventVisibility", "FRIENDS")).andExpect(status().isOk());

        assertThat(visibilityOf(future)).isEqualTo("FRIENDS");
        assertThat(visibilityOf(draft)).isEqualTo("FRIENDS");
        assertThat(visibilityOf(cancelled)).isEqualTo("PUBLIC");
        assertThat(visibilityOf(started)).isEqualTo("PUBLIC");
        assertThat(visibilityOf(ofCommunity)).isEqualTo("PUBLIC");

        mine(ana, Map.of("eventVisibility", "PUBLIC")).andExpect(status().isOk());
        assertThat(visibilityOf(future)).isEqualTo("PUBLIC");
        mine(ana, Map.of("eventVisibility", "COMMUNITY")).andExpect(status().isBadRequest());
    }

    @Test
    void theOwner_closesTheEventsOfTheCommunity_andWhoIsAlreadyIn_keepsSeeingThem() throws Exception {
        UserAccount owner = testData.createUser();
        Community community = testData.createCommunity(owner);
        UserAccount member = testData.createUser();
        communityService.joinCommunity(community.getPublicId(), member);
        UserAccount guest = testData.createUser();
        UserAccount stranger = testData.createUser();
        UUID future = create(member, event(Map.of("communityId", community.getPublicId())));
        mockMvc.perform(post("/api/events/" + future + "/join").with(auth.bearer(guest))).andExpect(status().isOk());

        community(owner, community, Map.of("eventVisibility", "COMMUNITY")).andExpect(status().isOk())
                .andExpect(jsonPath("$.eventVisibility").value("COMMUNITY"));

        assertThat(visibilityOf(future)).isEqualTo("COMMUNITY");
        mockMvc.perform(get("/api/events/" + future).with(auth.bearer(guest))).andExpect(status().isOk());
        mockMvc.perform(get("/api/events").param("q", titleOf(future)).with(auth.bearer(guest)))
                .andExpect(jsonPath("$.content.length()").value(1));
        mockMvc.perform(get("/api/events/" + future).with(auth.bearer(stranger))).andExpect(status().isNotFound());
        // New ones take it, also from an old client that sends PUBLIC
        assertThat(visibilityOf(create(member, event(Map.of("communityId", community.getPublicId(), "visibility", "PUBLIC")))))
                .isEqualTo("COMMUNITY");
        mockMvc.perform(get("/api/communities/me").with(auth.bearer(member)))
                .andExpect(jsonPath("$.content[0].eventVisibility").value("COMMUNITY"));
    }

    @Test
    void anExpelledMember_stillIn_doesNotGetItBack_whenTheCommunityClosesItsEvents() throws Exception {
        UserAccount owner = testData.createUser();
        Community community = testData.createCommunity(owner);
        UserAccount expelled = testData.createUser();
        communityService.joinCommunity(community.getPublicId(), expelled);
        UUID id = create(owner, event(Map.of("communityId", community.getPublicId())));
        mockMvc.perform(post("/api/events/" + id + "/join").with(auth.bearer(expelled))).andExpect(status().isOk());
        moderation.ban(community.getPublicId(), expelled.getUsername(), "spam", owner);

        community(owner, community, Map.of("eventVisibility", "COMMUNITY")).andExpect(status().isOk());

        mockMvc.perform(get("/api/events/" + id).with(auth.bearer(expelled))).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/events/" + id + "/chat").with(auth.bearer(expelled))).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/events").param("q", titleOf(id)).with(auth.bearer(expelled)))
                .andExpect(jsonPath("$.content.length()").value(0));
        mockMvc.perform(get("/api/events/upcoming-near").with(auth.bearer(expelled)))
                .andExpect(jsonPath("$.events.length()").value(0));
    }

    @Test
    void onlyTheOwner_changesIt_notAModerator_andOnlyToEveryoneOrMembers() throws Exception {
        UserAccount owner = testData.createUser();
        Community community = testData.createCommunity(owner);
        UserAccount member = testData.createUser();
        communityService.joinCommunity(community.getPublicId(), member);

        moderation.changeRole(community.getPublicId(), member.getUsername(), CommunityRole.MODERATOR, owner);
        community(member, community, Map.of("eventVisibility", "COMMUNITY")).andExpect(status().isForbidden());
        community(owner, community, Map.of("eventVisibility", "FRIENDS")).andExpect(status().isBadRequest());
        community(owner, community, Map.of("eventVisibility", "COMMUNITY")).andExpect(status().isOk());
        mockMvc.perform(get("/api/communities/" + community.getSlug()).with(auth.bearer(member)))
                .andExpect(jsonPath("$.eventVisibility").value("COMMUNITY"));
    }

    @Test
    void forHerFollowers_herFollowersSeeIt_notAPendingRequest_norAStranger() throws Exception {
        UserAccount ana = testData.createPrivateUser();
        UserAccount follower = testData.createUser();
        followService.followUser(follower.getId(), ana.getUsername());
        followService.approveRequest(ana.getId(), follower.getUsername());
        UserAccount pending = testData.createUser();
        followService.followUser(pending.getId(), ana.getUsername());
        UserAccount sheFollows = testData.createUser();
        followService.followUser(ana.getId(), sheFollows.getUsername());
        UserAccount stranger = testData.createUser();

        mine(ana, Map.of("eventVisibility", "FOLLOWERS")).andExpect(status().isOk())
                .andExpect(jsonPath("$.eventVisibility").value("FOLLOWERS"));
        UUID id = create(ana, event(Map.of()));
        assertThat(visibilityOf(id)).isEqualTo("FOLLOWERS");

        mockMvc.perform(get("/api/events/" + id).with(auth.bearer(follower))).andExpect(status().isOk());
        mockMvc.perform(get("/api/events").param("q", titleOf(id)).with(auth.bearer(follower)))
                .andExpect(jsonPath("$.content.length()").value(1));
        mockMvc.perform(get("/api/events/upcoming-near").with(auth.bearer(follower)))
                .andExpect(jsonPath("$.events[?(@.id == '" + id + "')]").isNotEmpty());
        for (UserAccount not : new UserAccount[] {pending, sheFollows, stranger}) {
            mockMvc.perform(get("/api/events/" + id).with(auth.bearer(not))).andExpect(status().isNotFound());
            mockMvc.perform(get("/api/events").param("q", titleOf(id)).with(auth.bearer(not)))
                    .andExpect(jsonPath("$.content.length()").value(0));
        }
    }

    @Test
    void aRequest_canStillNarrowIt() throws Exception {
        UserAccount owner = testData.createUser();
        Community community = testData.createCommunity(owner);
        assertThat(visibilityOf(create(owner, event(Map.of("communityId", community.getPublicId(), "visibility", "COMMUNITY")))))
                .isEqualTo("COMMUNITY");
        assertThat(visibilityOf(create(owner, event(Map.of("visibility", "FRIENDS"))))).isEqualTo("FRIENDS");
        // ...but never widen it: with «Solo amigas» set, asking for followers keeps it for friends
        mine(owner, Map.of("eventVisibility", "FRIENDS")).andExpect(status().isOk());
        assertThat(visibilityOf(create(owner, event(Map.of("visibility", "FOLLOWERS"))))).isEqualTo("FRIENDS");
        mockMvc.perform(post("/api/events").with(auth.bearer(owner)).contentType(MediaType.APPLICATION_JSON)
                        .content(json(io.github.yagogefaell.asaltamontes.support.TestDataFactory.publishable(event(Map.of("communityId", community.getPublicId(), "visibility", "FOLLOWERS"))))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void aNewAccount_startsWithHerFollowers_andHerFirstEventIsForThem() throws Exception {
        UserAccount ana = testData.createPrivateUser();
        mockMvc.perform(get("/api/users/me").with(auth.bearer(ana))).andExpect(jsonPath("$.eventVisibility").value("FOLLOWERS"));
        assertThat(visibilityOf(create(ana, event(Map.of())))).isEqualTo("FOLLOWERS");
        // She may open them, for all of them or for one
        mine(ana, Map.of("eventVisibility", "PUBLIC")).andExpect(status().isOk())
                .andExpect(jsonPath("$.eventVisibility").value("PUBLIC"));
        assertThat(visibilityOf(create(ana, event(Map.of())))).isEqualTo("PUBLIC");
    }

    @Test
    void goingPrivate_narrowsTheSettingToHerFollowers_butNotTheEventsSheAlreadyCreated() throws Exception {
        UserAccount ana = testData.createUser();
        Community community = testData.createCommunity(ana);
        UUID before = create(ana, event(Map.of()));
        UUID ofCommunity = create(ana, event(Map.of("communityId", community.getPublicId())));

        mine(ana, Map.of("isPublicProfile", false)).andExpect(status().isOk())
                .andExpect(jsonPath("$.eventVisibility").value("FOLLOWERS"));

        assertThat(visibilityOf(before)).isEqualTo("PUBLIC");
        assertThat(visibilityOf(ofCommunity)).isEqualTo("PUBLIC");
        assertThat(visibilityOf(create(ana, event(Map.of())))).isEqualTo("FOLLOWERS");
        assertThat(visibilityOf(create(ana, event(Map.of("communityId", community.getPublicId()))))).isEqualTo("PUBLIC");

        // Going public again leaves it as it is: opening it is her choice
        mine(ana, Map.of("isPublicProfile", true)).andExpect(status().isOk())
                .andExpect(jsonPath("$.eventVisibility").value("FOLLOWERS"));
    }

    @Test
    void goingPrivate_keepsFriends_andWhatSheChoosesInTheSameRequestWins() throws Exception {
        UserAccount friendsOnly = testData.createUser();
        mine(friendsOnly, Map.of("eventVisibility", "FRIENDS")).andExpect(status().isOk());
        mine(friendsOnly, Map.of("isPublicProfile", false)).andExpect(status().isOk())
                .andExpect(jsonPath("$.eventVisibility").value("FRIENDS"));

        UserAccount open = testData.createUser();
        mine(open, Map.of("isPublicProfile", false, "eventVisibility", "PUBLIC")).andExpect(status().isOk())
                .andExpect(jsonPath("$.eventVisibility").value("PUBLIC"));

        UserAccount narrow = testData.createUser();
        UUID before = create(narrow, event(Map.of()));
        mine(narrow, Map.of("isPublicProfile", false, "eventVisibility", "FRIENDS")).andExpect(status().isOk())
                .andExpect(jsonPath("$.eventVisibility").value("FRIENDS"));
        // An explicit choice still moves her future events (T94)
        assertThat(visibilityOf(before)).isEqualTo("FRIENDS");
    }

    private Map<String, Object> event(Map<String, Object> extra) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("title", testData.uniqueName("Ajuste"));
        body.put("type", "MEETUP");
        body.put("timezone", "Europe/Madrid");
        body.put("startsAt", Instant.now().plus(Duration.ofDays(2)).truncatedTo(ChronoUnit.SECONDS).toString());
        body.putAll(extra);
        return body;
    }

    private UUID create(UserAccount user, Map<String, Object> body) throws Exception {
        String response = mockMvc.perform(post("/api/events").with(auth.bearer(user))
                        .contentType(MediaType.APPLICATION_JSON).content(json(io.github.yagogefaell.asaltamontes.support.TestDataFactory.publishable(body))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return UUID.fromString(objectMapper.readTree(response).get("id").asText());
    }

    private ResultActions mine(UserAccount user, Map<String, Object> changes) throws Exception {
        return mockMvc.perform(patch("/api/users/me").with(auth.bearer(user))
                .contentType(MediaType.APPLICATION_JSON).content(json(changes)));
    }

    private ResultActions community(UserAccount user, Community community, Map<String, Object> changes) throws Exception {
        return mockMvc.perform(patch("/api/communities/" + community.getPublicId()).with(auth.bearer(user))
                .contentType(MediaType.APPLICATION_JSON).content(json(changes)));
    }

    private String visibilityOf(UUID id) {
        return jdbc.queryForObject("SELECT visibility FROM events WHERE public_id = ?", String.class, id);
    }

    private String titleOf(UUID id) {
        return jdbc.queryForObject("SELECT title FROM events WHERE public_id = ?", String.class, id);
    }
}
