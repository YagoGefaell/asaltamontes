package io.github.yagogefaell.asaltamontes.event.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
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
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.ResultActions;

import io.github.yagogefaell.asaltamontes.community.domain.Community;
import io.github.yagogefaell.asaltamontes.community.service.CommunityService;
import io.github.yagogefaell.asaltamontes.event.service.OpenEventsLimit;
import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;

/**
 * T78 (D-062): at most 3 published events still to come per organizer. Drafts, cancelled and past ones do not count, nor
 * the ones signed by a verified community; the captains of a verified community have no limit. Two publications at the
 * same time cannot both slip under it.
 */
class OpenEventsLimitIT extends AbstractIntegrationTest {

    private static final String LIMIT_MESSAGE = "Ya tienes 3 quedadas abiertas. Publica esta cuando pase alguna";

    @Autowired private OpenEventsLimit openEventsLimit;
    @Autowired private CommunityService communityService;
    @Autowired private JdbcTemplate jdbc;

    @BeforeEach
    void limitOn() {
        ReflectionTestUtils.setField(openEventsLimit, "max", 3);
    }

    @AfterEach
    void limitOff() {
        ReflectionTestUtils.setField(openEventsLimit, "max", 1000);
    }

    @Test
    void theFourthOpenEvent_isNotPublished_butCanBeKeptAsADraft() throws Exception {
        UserAccount ana = testData.createUser();
        for (int i = 0; i < 3; i++) {
            create(ana, event(true)).andExpect(status().isCreated());
        }

        create(ana, event(true))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("OPEN_EVENTS_LIMIT"))
                .andExpect(jsonPath("$.detail").value(LIMIT_MESSAGE));
        // An old client (no «publish») publishes too: same limit
        Map<String, Object> old = event(true);
        old.remove("publish");
        create(ana, old).andExpect(status().isConflict());

        UUID draft = id(create(ana, event(false)).andExpect(status().isCreated()));
        publish(ana, draft).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("OPEN_EVENTS_LIMIT"));
        assertThat(statusOf(draft)).isEqualTo("DRAFT");
        assertThat(openCount(ana)).isEqualTo(3);
    }

    @Test
    void draftsCancelledAndPastEvents_doNotCount() throws Exception {
        UserAccount ana = testData.createUser();
        for (int i = 0; i < 3; i++) {
            create(ana, event(false)).andExpect(status().isCreated());
        }
        UUID cancelled = id(create(ana, event(true)).andExpect(status().isCreated()));
        UUID past = id(create(ana, event(true)).andExpect(status().isCreated()));
        create(ana, event(true)).andExpect(status().isCreated());
        create(ana, event(true)).andExpect(status().isConflict());

        mockMvc.perform(post("/api/events/" + cancelled + "/cancel").with(auth.bearer(ana))).andExpect(status().isOk());
        create(ana, event(true)).andExpect(status().isCreated());
        create(ana, event(true)).andExpect(status().isConflict());

        jdbc.update("UPDATE events SET starts_at = now() - interval '1 day', ends_at = NULL WHERE public_id = ?", past);
        UUID draft = id(create(ana, event(false)).andExpect(status().isCreated()));
        publish(ana, draft).andExpect(status().isOk());
    }

    @Test
    void theCaptainsOfAVerifiedCommunity_haveNoLimit() throws Exception {
        UserAccount owner = testData.createUser();
        Community community = testData.createCommunity(owner);
        UserAccount moderator = testData.createUser();
        communityService.joinCommunity(community.getPublicId(), moderator);
        jdbc.update("UPDATE community_members SET role = 'MODERATOR' WHERE community_id = ? AND user_account_id = ?",
                community.getId(), moderator.getId());
        verify(community);

        for (UserAccount captain : List.of(owner, moderator)) {
            for (int i = 0; i < 4; i++) {
                create(captain, event(true)).andExpect(status().isCreated());
            }
        }
    }

    @Test
    void theCaptainsOfACommunityNotVerified_haveTheLimit_andWhatTheySignCounts() throws Exception {
        UserAccount owner = testData.createUser();
        Community community = testData.createCommunity(owner);
        for (int i = 0; i < 3; i++) {
            create(owner, hosted(community)).andExpect(status().isCreated());
        }

        create(owner, hosted(community)).andExpect(status().isConflict());
        create(owner, event(true)).andExpect(status().isConflict());
    }

    @Test
    void whatIsSignedByAVerifiedCommunity_doesNotCount_onceSheIsNoLongerItsCaptain() throws Exception {
        UserAccount owner = testData.createUser();
        Community community = testData.createCommunity(owner);
        UserAccount bea = testData.createUser();
        communityService.joinCommunity(community.getPublicId(), bea);
        jdbc.update("UPDATE community_members SET role = 'MODERATOR' WHERE community_id = ? AND user_account_id = ?",
                community.getId(), bea.getId());
        verify(community);
        for (int i = 0; i < 4; i++) {
            create(bea, hosted(community)).andExpect(status().isCreated());
        }

        // Back to plain member: the limit is hers again, and the four signed by the community are not part of it
        jdbc.update("UPDATE community_members SET role = 'MEMBER' WHERE community_id = ? AND user_account_id = ?",
                community.getId(), bea.getId());
        for (int i = 0; i < 3; i++) {
            create(bea, event(true)).andExpect(status().isCreated());
        }
        create(bea, event(true)).andExpect(status().isConflict());
    }

    @Test
    void aDraftSignedByAVerifiedCommunity_isPublished_overTheLimitOfItsOrganizer() throws Exception {
        UserAccount owner = testData.createUser();
        Community community = testData.createCommunity(owner);
        UserAccount bea = testData.createUser();
        communityService.joinCommunity(community.getPublicId(), bea);
        jdbc.update("UPDATE community_members SET role = 'MODERATOR' WHERE community_id = ? AND user_account_id = ?",
                community.getId(), bea.getId());
        Map<String, Object> signed = hosted(community);
        signed.put("publish", false);
        UUID draft = id(create(bea, signed).andExpect(status().isCreated()));
        for (int i = 0; i < 3; i++) {
            create(bea, event(true)).andExpect(status().isCreated());
        }
        publish(bea, draft).andExpect(status().isConflict());

        verify(community);
        jdbc.update("UPDATE community_members SET role = 'MEMBER' WHERE community_id = ? AND user_account_id = ?",
                community.getId(), bea.getId());
        // The owner publishes it for the community: signed by a verified one, it is not limited
        publish(owner, draft).andExpect(status().isOk());
    }

    @Test
    void anEventAlreadyStarted_movedToTheFuture_countsAsANewOpenOne() throws Exception {
        UserAccount ana = testData.createUser();
        UUID started = id(create(ana, event(true)).andExpect(status().isCreated()));
        jdbc.update("UPDATE events SET starts_at = now() - interval '10 minutes', ends_at = now() + interval '1 hour' WHERE public_id = ?", started);
        for (int i = 0; i < 3; i++) {
            create(ana, event(true)).andExpect(status().isCreated());
        }

        String later = Instant.now().plus(Duration.ofDays(7)).truncatedTo(ChronoUnit.SECONDS).toString();
        mockMvc.perform(patch("/api/events/" + started).with(auth.bearer(ana)).contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("startsAt", later, "durationMin", 60))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("OPEN_EVENTS_LIMIT"));
        assertThat(jdbc.queryForObject("SELECT starts_at < now() FROM events WHERE public_id = ?", Boolean.class, started)).isTrue();

        // A future one changing its date is not a new one
        UUID future = id(create(ana, event(false)).andExpect(status().isCreated()));
        mockMvc.perform(patch("/api/events/" + future).with(auth.bearer(ana)).contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("startsAt", later)))).andExpect(status().isOk());
    }

    @Test
    void aCaptainPublishingTheDraftOfAnother_isToldItIsHerOrganizersLimit() throws Exception {
        UserAccount owner = testData.createUser();
        Community community = testData.createCommunity(owner);
        UserAccount bea = testData.createUser();
        communityService.joinCommunity(community.getPublicId(), bea);
        jdbc.update("UPDATE community_members SET role = 'MODERATOR' WHERE community_id = ? AND user_account_id = ?",
                community.getId(), bea.getId());
        Map<String, Object> signed = hosted(community);
        signed.put("publish", false);
        UUID draft = id(create(bea, signed).andExpect(status().isCreated()));
        for (int i = 0; i < 3; i++) {
            create(bea, event(true)).andExpect(status().isCreated());
        }

        publish(owner, draft).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Su organizadora ya tiene 3 quedadas abiertas. Publícala cuando pase alguna"));
    }

    @Test
    void twoPublicationsAtTheSameTime_doNotBothSlipUnderTheLimit() throws Exception {
        UserAccount ana = testData.createUser();
        for (int i = 0; i < 2; i++) {
            create(ana, event(true)).andExpect(status().isCreated());
        }
        List<UUID> drafts = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            drafts.add(id(create(ana, event(false)).andExpect(status().isCreated())));
        }

        ExecutorService pool = Executors.newFixedThreadPool(drafts.size());
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<Integer>> results = new ArrayList<>();
            for (UUID draft : drafts) {
                Callable<Integer> call = () -> {
                    start.await();
                    return publish(ana, draft).andReturn().getResponse().getStatus();
                };
                results.add(pool.submit(call));
            }
            start.countDown();
            int published = 0;
            for (Future<Integer> result : results) {
                int code = result.get();
                assertThat(code).isIn(200, 409);
                if (code == 200) {
                    published++;
                }
            }
            assertThat(published).isEqualTo(1);
        } finally {
            pool.shutdownNow();
        }
        assertThat(openCount(ana)).isEqualTo(3);
    }

    private void verify(Community community) {
        jdbc.update("UPDATE communities SET verified_at = now() WHERE id = ?", community.getId());
    }

    private long openCount(UserAccount user) {
        return jdbc.queryForObject("SELECT count(*) FROM events WHERE organizer_id = ? AND status = 'SCHEDULED' AND starts_at > now()",
                Long.class, user.getId());
    }

    private String statusOf(UUID id) {
        return jdbc.queryForObject("SELECT status FROM events WHERE public_id = ?", String.class, id);
    }

    private ResultActions create(UserAccount user, Map<String, Object> body) throws Exception {
        return mockMvc.perform(post("/api/events").with(auth.bearer(user)).contentType(MediaType.APPLICATION_JSON).content(json(io.github.yagogefaell.asaltamontes.support.TestDataFactory.publishable(body))));
    }

    private ResultActions publish(UserAccount user, UUID id) throws Exception {
        return mockMvc.perform(post("/api/events/" + id + "/publish").with(auth.bearer(user)));
    }

    private UUID id(ResultActions created) throws Exception {
        return UUID.fromString(objectMapper.readTree(created.andReturn().getResponse().getContentAsString()).get("id").asText());
    }

    private Map<String, Object> hosted(Community community) {
        Map<String, Object> body = event(true);
        body.put("communityId", community.getPublicId());
        body.put("hostedByCommunity", true);
        return body;
    }

    private Map<String, Object> event(boolean publish) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("title", testData.uniqueName("Abierta"));
        body.put("type", "MEETUP");
        body.put("timezone", "Europe/Madrid");
        body.put("startsAt", Instant.now().plus(Duration.ofDays(3)).truncatedTo(ChronoUnit.SECONDS).toString());
        body.put("meetingPointName", "Alameda");
        body.put("latitude", 42.88);
        body.put("longitude", -8.54);
        body.put("distanceKm", 8);
        body.put("level", "ALL");
        body.put("terrain", "MIXED");
        body.put("publish", publish);
        return body;
    }
}
