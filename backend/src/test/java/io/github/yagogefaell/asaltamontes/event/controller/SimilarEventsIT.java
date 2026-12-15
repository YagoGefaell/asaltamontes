package io.github.yagogefaell.asaltamontes.event.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import com.fasterxml.jackson.databind.JsonNode;

import io.github.yagogefaell.asaltamontes.community.domain.Community;
import io.github.yagogefaell.asaltamontes.community.service.CommunityService;
import io.github.yagogefaell.asaltamontes.community.service.CommunityModerationService;
import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import io.github.yagogefaell.asaltamontes.user.service.BlockService;
import io.github.yagogefaell.asaltamontes.user.service.FollowService;

/**
 * T78: «Ya hay una quedada cerca a esa hora». Published events within 1 km and 1 h, at most 3, the closest in time first,
 * and only the ones she can see (COMMUNITY, «Solo amigas», blocks, drafts and cancelled ones). Each test uses its own spot
 * on the map, far from the events of the other ITs in the shared database.
 */
class SimilarEventsIT extends AbstractIntegrationTest {

    /** About 500 m of latitude. */
    private static final double HALF_KM = 0.0045;

    @Autowired private CommunityService communityService;
    @Autowired private CommunityModerationService moderationService;
    @Autowired private FollowService followService;
    @Autowired private BlockService blockService;

    @Test
    void aPublicEventNearAtThatTime_isFound_withItsPublicIdOnly() throws Exception {
        double[] spot = spot();
        Instant at = start();
        UserAccount org = testData.createUser();
        UUID id = create(org, event(spot, at));
        UserAccount ana = testData.createUser();

        JsonNode found = similar(ana, at.plus(Duration.ofMinutes(45)), spot[0] + HALF_KM, spot[1]);
        assertThat(found).hasSize(1);
        assertThat(found.get(0).get("id").asText()).isEqualTo(id.toString());
        assertThat(found.get(0).get("organizerUsername").asText()).isEqualTo(org.getUsername());
        assertThat(found.get(0).has("organizerId")).isFalse();
    }

    @Test
    void fartherThan1Km_orMoreThan1HourAway_isNotFound() throws Exception {
        double[] spot = spot();
        Instant at = start();
        create(testData.createUser(), event(spot, at));
        UserAccount ana = testData.createUser();

        assertThat(similar(ana, at, spot[0] + 3 * HALF_KM, spot[1])).isEmpty();
        assertThat(similar(ana, at.plus(Duration.ofMinutes(61)), spot[0], spot[1])).isEmpty();
        assertThat(similar(ana, at.minus(Duration.ofMinutes(61)), spot[0], spot[1])).isEmpty();
        assertThat(similar(ana, at.minus(Duration.ofMinutes(59)), spot[0], spot[1])).hasSize(1);
    }

    @Test
    void atMost3_theClosestInTimeFirst() throws Exception {
        double[] spot = spot();
        Instant at = start();
        UserAccount org = testData.createUser();
        List<UUID> ids = new ArrayList<>();
        for (int minutes : new int[] {50, -10, 30, -40}) {
            ids.add(create(org, event(spot, at.plus(Duration.ofMinutes(minutes)))));
        }

        mockMvc.perform(get("/api/events/similar").with(auth.bearer(testData.createUser()))
                        .param("startsAt", at.toString()).param("lat", String.valueOf(spot[0])).param("lng", String.valueOf(spot[1])))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(3)))
                .andExpect(jsonPath("$[*].id").value(contains(ids.get(1).toString(), ids.get(2).toString(), ids.get(3).toString())));
    }

    @Test
    void draftsAndCancelledEvents_areNotFound() throws Exception {
        double[] spot = spot();
        Instant at = start();
        UserAccount org = testData.createUser();
        Map<String, Object> draft = event(spot, at);
        draft.put("publish", false);
        create(org, draft);
        UUID cancelled = create(org, event(spot, at));
        mockMvc.perform(post("/api/events/" + cancelled + "/cancel").with(auth.bearer(org))).andExpect(status().isOk());

        assertThat(similar(org, at, spot[0], spot[1])).isEmpty();
    }

    @Test
    void aMembersOnlyEvent_isOnlyFoundByItsMembers() throws Exception {
        double[] spot = spot();
        Instant at = start();
        UserAccount owner = testData.createUser();
        Community community = testData.createCommunity(owner);
        Map<String, Object> body = event(spot, at);
        body.put("communityId", community.getPublicId());
        body.put("visibility", "COMMUNITY");
        create(owner, body);
        UserAccount member = testData.createUser();
        communityService.joinCommunity(community.getPublicId(), member);
        UserAccount stranger = testData.createUser();

        assertThat(similar(member, at, spot[0], spot[1])).hasSize(1);
        assertThat(similar(stranger, at, spot[0], spot[1])).isEmpty();

        moderationService.ban(community.getPublicId(), member.getUsername(), null, owner);
        assertThat(similar(member, at, spot[0], spot[1])).isEmpty();
    }

    @Test
    void aFriendsOnlyEvent_isOnlyFoundByHerFriends_andABlockHidesAnyEvent() throws Exception {
        double[] spot = spot();
        Instant at = start();
        UserAccount org = testData.createUser();
        Map<String, Object> friendsOnly = event(spot, at);
        friendsOnly.put("visibility", "FRIENDS");
        create(org, friendsOnly);
        UserAccount friend = testData.createUser();
        followService.followUser(org.getId(), friend.getUsername());
        followService.followUser(friend.getId(), org.getUsername());
        UserAccount follower = testData.createUser();
        followService.followUser(follower.getId(), org.getUsername());

        assertThat(similar(friend, at, spot[0], spot[1])).hasSize(1);
        assertThat(similar(follower, at, spot[0], spot[1])).isEmpty();

        double[] other = spot();
        create(org, event(other, at));
        assertThat(similar(follower, at, other[0], other[1])).hasSize(1);
        blockService.block(org.getId(), follower.getUsername());
        assertThat(similar(follower, at, other[0], other[1])).isEmpty();
        assertThat(similar(friend, at, other[0], other[1])).hasSize(1);
    }

    @Test
    void invalidOrMissingParameters_are400() throws Exception {
        UserAccount ana = testData.createUser();
        String at = start().toString();
        mockMvc.perform(get("/api/events/similar").with(auth.bearer(ana)).param("startsAt", at).param("lat", "91").param("lng", "0"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/events/similar").with(auth.bearer(ana)).param("startsAt", at).param("lat", "NaN").param("lng", "0"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/events/similar").with(auth.bearer(ana)).param("startsAt", at).param("lat", "42"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/events/similar").param("startsAt", at).param("lat", "42").param("lng", "-8"))
                .andExpect(status().isUnauthorized());
        // An extreme date finds nothing instead of overflowing
        for (String extreme : new String[] {"+1000000000-12-31T23:59:59Z", "-1000000000-01-01T00:00:00Z"}) {
            mockMvc.perform(get("/api/events/similar").with(auth.bearer(ana)).param("startsAt", extreme).param("lat", "42").param("lng", "-8"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
        }
    }

    private JsonNode similar(UserAccount user, Instant startsAt, double lat, double lng) throws Exception {
        String body = mockMvc.perform(get("/api/events/similar").with(auth.bearer(user))
                        .param("startsAt", startsAt.toString()).param("lat", String.valueOf(lat)).param("lng", String.valueOf(lng)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body);
    }

    private UUID create(UserAccount user, Map<String, Object> body) throws Exception {
        ResultActions created = mockMvc.perform(post("/api/events").with(auth.bearer(user))
                .contentType(MediaType.APPLICATION_JSON).content(json(io.github.yagogefaell.asaltamontes.support.TestDataFactory.publishable(body)))).andExpect(status().isCreated());
        return UUID.fromString(objectMapper.readTree(created.andReturn().getResponse().getContentAsString()).get("id").asText());
    }

    /** A spot of its own in the South Atlantic: no other IT puts events there. */
    private static double[] spot() {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        return new double[] {-40 + random.nextDouble() * 10, -30 + random.nextDouble() * 10};
    }

    private static Instant start() {
        return Instant.now().plus(Duration.ofDays(5)).truncatedTo(ChronoUnit.MINUTES);
    }

    private Map<String, Object> event(double[] spot, Instant startsAt) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("title", testData.uniqueName("Cerca"));
        body.put("type", "MEETUP");
        body.put("timezone", "Europe/Madrid");
        body.put("startsAt", startsAt.toString());
        body.put("meetingPointName", "Faro");
        body.put("latitude", spot[0]);
        body.put("longitude", spot[1]);
        body.put("distanceKm", 8);
        body.put("level", "ALL");
        body.put("terrain", "MIXED");
        body.put("publish", true);
        return body;
    }
}
