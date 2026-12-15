package io.github.yagogefaell.asaltamontes.event.controller;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
import io.github.yagogefaell.asaltamontes.community.service.CommunityModerationService;
import io.github.yagogefaell.asaltamontes.community.service.CommunityService;
import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.user.service.BlockService;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;

/** T57b (Q-4): drafts only their organizer sees, and nothing is published without what a runner needs to decide. */
class EventDraftsIT extends AbstractIntegrationTest {

    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private CommunityService communityService;
    @Autowired private CommunityModerationService moderationService;
    @Autowired private BlockService blockService;

    private static final Instant NEXT_WEEK = Instant.now().plus(7, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);

    @Test
    void aDraft_isOnlyForItsOrganizer() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        String title = testData.uniqueName("Borrador");
        UUID id = idOf(create(ana, body(title, Map.of("publish", false)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("DRAFT")));

        mockMvc.perform(get("/api/events/" + id).with(auth.bearer(ana))).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DRAFT"));
        mockMvc.perform(get("/api/events/drafts").with(auth.bearer(ana)))
                .andExpect(jsonPath("$.content[*].title").value(hasItem(title)));

        mockMvc.perform(get("/api/events/" + id).with(auth.bearer(bea))).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/events/" + id + ".ics").with(auth.bearer(bea))).andExpect(status().isNotFound());
        mockMvc.perform(post("/api/events/" + id + "/join").with(auth.bearer(bea))).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/events/drafts").with(auth.bearer(bea)))
                .andExpect(jsonPath("$.content[*].title").value(not(hasItem(title))));
        // Not in any listing, not even hers: the drafts have their own
        for (UserAccount who : new UserAccount[] {ana, bea}) {
            mockMvc.perform(get("/api/events").param("q", title).with(auth.bearer(who)))
                    .andExpect(jsonPath("$.content[*].title").value(not(hasItem(title))));
        }
        mockMvc.perform(get("/api/events").param("minLat", "42").param("maxLat", "43").param("minLng", "-9").param("maxLng", "-8")
                        .with(auth.bearer(bea)))
                .andExpect(jsonPath("$.content[*].title").value(not(hasItem(title))));
    }

    @Test
    void publishing_saysWhatIsMissing_inTheOrderOfTheForm_thenPublishes() throws Exception {
        UserAccount ana = testData.createUser();
        String title = testData.uniqueName("Escaleras");
        UUID id = idOf(create(ana, body(title, Map.of("publish", false, "meetingPointName", "Por Definir"))));

        publish(ana, id)
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("EVENT_INCOMPLETE"))
                .andExpect(jsonPath("$.missing").value(contains("meetingPoint", "meetingPointName", "distanceKm", "level", "terrain")))
                .andExpect(jsonPath("$.errors.terrain").value("terreno"));

        update(ana, id, Map.of("latitude", 42.21, "longitude", -8.72, "meetingPointName", "Castrelos",
                "distanceKm", 5, "level", "ALL")).andExpect(status().isOk());
        publish(ana, id).andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.missing").value(contains("terrain")));

        update(ana, id, Map.of("terrain", "MIXED")).andExpect(status().isOk());
        publish(ana, id).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("SCHEDULED"));
        // Idempotent, and now visible to everybody
        publish(ana, id).andExpect(status().isOk());
        mockMvc.perform(get("/api/events").param("q", title).with(auth.bearer(testData.createUser())))
                .andExpect(jsonPath("$.content[*].title").value(hasItem(title)));
        mockMvc.perform(get("/api/events/" + id + "/chat").with(auth.bearer(ana))).andExpect(status().isOk());
    }

    @Test
    void someoneElse_cannotPublishIt() throws Exception {
        UserAccount ana = testData.createUser();
        UUID id = idOf(create(ana, body("Ajena", Map.of("publish", false))));
        publish(testData.createUser(), id).andExpect(status().isNotFound());
    }

    @Test
    void createAndPublish_needsEverything() throws Exception {
        UserAccount ana = testData.createUser();
        create(ana, body("Incompleta", Map.of("publish", true)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.missing").value(contains("meetingPoint", "distanceKm", "level", "terrain")));
        create(ana, body("Completa", complete(Map.of("publish", true))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("SCHEDULED"));
    }

    @Test
    void withoutPublish_itNeedsEverythingToo_soTheMapCountsEveryPublishedEvent() throws Exception {
        // BUG-151: two in the same place, one without a point on the map. Absent publish used to publish it with nothing
        // required, and the map (by coordinates) left it out while the list counted it
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        String city = testData.uniqueName("Coruxo");
        String withoutPoint = testData.uniqueName("Sin punto");
        String withPoint = testData.uniqueName("Con punto");
        create(ana, body(withoutPoint, Map.of("city", city)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.missing").value(contains("meetingPoint", "distanceKm", "level", "terrain")));
        create(ana, body(withoutPoint, Map.of("city", city, "publish", false)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("DRAFT"));
        create(ana, body(withPoint, complete(Map.of("city", city))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("SCHEDULED"));

        // The list of the city and the map of the zone show the same ones: the published one
        mockMvc.perform(get("/api/events").param("city", city).with(auth.bearer(bea)))
                .andExpect(jsonPath("$.content[*].title").value(contains(withPoint)));
        mockMvc.perform(get("/api/events").param("city", city)
                        .param("minLat", "42").param("maxLat", "43").param("minLng", "-9").param("maxLng", "-8")
                        .with(auth.bearer(bea)))
                .andExpect(jsonPath("$.content[*].title").value(contains(withPoint)));
    }

    @Test
    void aPublishedEvent_cannotLoseWhatItNeeds_butOldOnesWithoutItCanStillBeEdited() throws Exception {
        UserAccount ana = testData.createUser();
        UUID id = idOf(create(ana, body("Publicada", complete(Map.of("publish", true)))));
        Map<String, Object> clear = new LinkedHashMap<>();
        clear.put("terrain", null);
        update(ana, id, clear).andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.missing").value(contains("terrain")));
        update(ana, id, Map.of("meetingPointName", "por definir")).andExpect(status().isUnprocessableEntity());

        // Published before T57a/T57b, without terrain: other changes still go through
        UUID old = idOf(create(ana, body("De antes", complete(Map.of()))));
        jdbcTemplate.update("UPDATE events SET terrain = NULL, distance_km = NULL WHERE public_id = ?", old);
        update(ana, old, Map.of("title", "De antes, retocada")).andExpect(status().isOk());
    }

    @Test
    void anExpelledMember_losesHerCommunityDrafts() throws Exception {
        UserAccount owner = testData.createUser();
        UserAccount lucia = testData.createUser();
        Community community = testData.createCommunity(owner);
        communityService.joinCommunity(community.getPublicId(), lucia);
        UUID id = idOf(create(lucia, body("Borrador de socia", Map.of("publish", false, "communityId", community.getPublicId(),
                "visibility", "COMMUNITY"))));
        String title = jdbcTemplate.queryForObject("SELECT title FROM events WHERE public_id = ?", String.class, id);

        moderationService.ban(community.getPublicId(), lucia.getUsername(), "spam", owner);

        publish(lucia, id).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/events/" + id).with(auth.bearer(lucia))).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/events/drafts").with(auth.bearer(lucia)))
                .andExpect(jsonPath("$.content[*].title").value(not(hasItem(title))));
        org.assertj.core.api.Assertions.assertThat(jdbcTemplate.queryForObject(
                "SELECT status FROM events WHERE public_id = ?", String.class, id)).isEqualTo("CANCELLED");
    }

    @Test
    void theStaffSeesAMembersDraft_butOnlyShePublishesIt() throws Exception {
        UserAccount owner = testData.createUser();
        UserAccount lucia = testData.createUser();
        Community community = testData.createCommunity(owner);
        communityService.joinCommunity(community.getPublicId(), lucia);
        UUID id = idOf(create(lucia, body("Suya", complete(Map.of("publish", false, "communityId", community.getPublicId())))));

        mockMvc.perform(get("/api/events/" + id).with(auth.bearer(owner))).andExpect(status().isOk());
        publish(owner, id).andExpect(status().isForbidden());
        publish(lucia, id).andExpect(status().isOk());
    }

    @Test
    void peopleAlreadyInAnEventThatWentBackToDraft_seeItAndCanLeave_butNobodyMovesUpUntilItIsPublished() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        UserAccount cris = testData.createUser();
        UUID id = idOf(create(ana, body("Migrada", complete(Map.of("publish", true, "capacity", 2)))));
        mockMvc.perform(post("/api/events/" + id + "/join").with(auth.bearer(bea))).andExpect(status().isOk());
        mockMvc.perform(post("/api/events/" + id + "/join").with(auth.bearer(cris)))
                .andExpect(jsonPath("$.myStatus").value("WAITLIST"));
        // What V47 does to an event without a real meeting point
        jdbcTemplate.update("UPDATE events SET status = 'DRAFT' WHERE public_id = ?", id);

        mockMvc.perform(get("/api/events/" + id).with(auth.bearer(bea))).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.canEdit").value(false));
        mockMvc.perform(get("/api/events/" + id).with(auth.bearer(testData.createUser()))).andExpect(status().isNotFound());
        publish(bea, id).andExpect(status().isForbidden());

        // More places in a draft: nobody moves up yet
        update(ana, id, Map.of("capacity", 3)).andExpect(status().isOk());
        mockMvc.perform(get("/api/events/" + id).with(auth.bearer(cris))).andExpect(jsonPath("$.myStatus").value("WAITLIST"));
        // Published: now she does
        publish(ana, id).andExpect(status().isOk());
        mockMvc.perform(get("/api/events/" + id).with(auth.bearer(cris))).andExpect(jsonPath("$.myStatus").value("GOING"));

        jdbcTemplate.update("UPDATE events SET status = 'DRAFT' WHERE public_id = ?", id);
        mockMvc.perform(post("/api/events/" + id + "/leave").with(auth.bearer(bea))).andExpect(status().isOk())
                .andExpect(jsonPath("$.myStatus").value("CANCELLED"));
    }

    @Test
    void aBlockWithTheOrganizer_cancelsHerPlaceInADraftToo() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        UUID id = idOf(create(ana, body("Bloqueo", complete(Map.of("publish", true)))));
        mockMvc.perform(post("/api/events/" + id + "/join").with(auth.bearer(bea))).andExpect(status().isOk());
        jdbcTemplate.update("UPDATE events SET status = 'DRAFT' WHERE public_id = ?", id);

        blockService.block(ana.getId(), bea.getUsername());

        org.assertj.core.api.Assertions.assertThat(jdbcTemplate.queryForObject("""
                SELECT a.status FROM event_attendees a JOIN events e ON e.id = a.event_id
                WHERE e.public_id = ? AND a.user_id = ?""", String.class, id, bea.getId())).isEqualTo("CANCELLED");
    }

    private Map<String, Object> complete(Map<String, Object> extra) {
        Map<String, Object> fields = new LinkedHashMap<>(Map.of("latitude", 42.21, "longitude", -8.72,
                "distanceKm", 8, "level", "BEGINNER", "terrain", "ROAD"));
        fields.putAll(extra);
        return fields;
    }

    private Map<String, Object> body(String title, Map<String, Object> overrides) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("title", title);
        body.put("type", "MEETUP");
        body.put("timezone", "Europe/Madrid");
        body.put("startsAt", NEXT_WEEK.toString());
        body.put("meetingPointName", "Castrelos");
        body.putAll(overrides);
        return body;
    }

    private ResultActions create(UserAccount user, Map<String, Object> body) throws Exception {
        return mockMvc.perform(post("/api/events").with(auth.bearer(user))
                .contentType(MediaType.APPLICATION_JSON).content(json(body)));
    }

    private ResultActions update(UserAccount user, UUID id, Map<String, Object> body) throws Exception {
        return mockMvc.perform(patch("/api/events/" + id).with(auth.bearer(user))
                .contentType(MediaType.APPLICATION_JSON).content(json(body)));
    }

    private ResultActions publish(UserAccount user, UUID id) throws Exception {
        return mockMvc.perform(post("/api/events/" + id + "/publish").with(auth.bearer(user)));
    }

    private UUID idOf(ResultActions result) throws Exception {
        return UUID.fromString(objectMapper.readTree(result.andReturn().getResponse().getContentAsString()).get("id").asText());
    }
}
