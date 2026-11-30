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

import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;

/** T57b (Q-4): drafts only their organizer sees, and nothing is published without what a runner needs to decide. */
class EventDraftsIT extends AbstractIntegrationTest {

    @Autowired private JdbcTemplate jdbcTemplate;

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
    void createAndPublish_needsEverything_butWithoutPublishItBehavesAsBefore() throws Exception {
        UserAccount ana = testData.createUser();
        create(ana, body("Incompleta", Map.of("publish", true)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.missing").value(contains("meetingPoint", "distanceKm", "level", "terrain")));
        create(ana, body("Completa", complete(Map.of("publish", true))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("SCHEDULED"));
        // The form of the current app does not send publish yet: published as until now
        create(ana, body("Como antes", Map.of()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("SCHEDULED"));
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
        UUID old = idOf(create(ana, body("De antes", Map.of())));
        update(ana, old, Map.of("title", "De antes, retocada")).andExpect(status().isOk());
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
