package io.github.yagogefaell.asaltamontes.event.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;

import io.github.yagogefaell.asaltamontes.media.ImageFixtures;
import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import io.github.yagogefaell.asaltamontes.user.service.BlockService;

/** T87a (D-067.1, D-067.2): the host, «primera vez» and «Qué saber». */
class EventFirstTimeIT extends AbstractIntegrationTest {

    @Autowired private JdbcTemplate jdbc;
    @Autowired private BlockService blocks;

    // ----- host -----

    @Test
    void theOrganizerChoosesTheHost_amongThoseGoing_orHerself() throws Exception {
        UserAccount org = testData.createUser();
        UserAccount going = testData.createUser();
        UserAccount maybe = testData.createUser();
        UserAccount stranger = testData.createUser();
        UUID id = newEvent(org, Map.of());
        join(going, id);
        mockMvc.perform(post("/api/events/" + id + "/maybe").with(auth.bearer(maybe))).andExpect(status().isOk());

        setHost(org, id, maybe.getUsername()).andExpect(status().isNotFound());
        setHost(org, id, stranger.getUsername()).andExpect(status().isNotFound());
        setHost(going, id, going.getUsername()).andExpect(status().isForbidden());

        setHost(org, id, org.getUsername()).andExpect(status().isOk())
                .andExpect(jsonPath("$.hostUsername").value(org.getUsername()));
        setHost(org, id, going.getUsername()).andExpect(status().isOk())
                .andExpect(jsonPath("$.hostUsername").value(going.getUsername()));
        mockMvc.perform(get("/api/events/" + id).with(auth.bearer(stranger)))
                .andExpect(jsonPath("$.hostUsername").value(going.getUsername()));

        setHost(org, id, null).andExpect(status().isOk()).andExpect(jsonPath("$.hostUsername").isEmpty());
    }

    @Test
    void whenTheHostLeaves_thePlaceIsEmpty_andTheOrganizerIsTold() throws Exception {
        UserAccount org = testData.createUser();
        UserAccount host = testData.createUser();
        UUID id = newEvent(org, Map.of());
        join(host, id);
        setHost(org, id, host.getUsername()).andExpect(status().isOk());

        mockMvc.perform(post("/api/events/" + id + "/leave").with(auth.bearer(host))).andExpect(status().isOk());

        mockMvc.perform(get("/api/events/" + id).with(auth.bearer(org))).andExpect(jsonPath("$.hostUsername").isEmpty());
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertThat(notifications(org, "EVENT_HOST_LEFT")).isEqualTo(1));
        assertThat(notifications(host, "EVENT_HOST_LEFT")).isZero();
    }

    @Test
    void aHostWhoBlocksTheOrganizer_losesThePost_silently() throws Exception {
        UserAccount org = testData.createUser();
        UserAccount host = testData.createUser();
        UUID id = newEvent(org, Map.of());
        join(host, id);
        setHost(org, id, host.getUsername()).andExpect(status().isOk());

        blocks.block(host.getId(), org.getUsername());

        mockMvc.perform(get("/api/events/" + id).with(auth.bearer(org))).andExpect(jsonPath("$.hostUsername").isEmpty());
        Thread.sleep(500);
        assertThat(notifications(org, "EVENT_HOST_LEFT")).isZero(); // the timing would give the block away
        setHost(org, id, host.getUsername()).andExpect(status().isNotFound());
    }

    @Test
    void aBlock_hidesTheHost() throws Exception {
        UserAccount org = testData.createUser();
        UserAccount host = testData.createUser();
        UserAccount viewer = testData.createUser();
        UUID id = newEvent(org, Map.of());
        join(host, id);
        setHost(org, id, host.getUsername()).andExpect(status().isOk());
        blocks.block(host.getId(), viewer.getUsername());

        mockMvc.perform(get("/api/events/" + id).with(auth.bearer(viewer))).andExpect(jsonPath("$.hostUsername").isEmpty());
    }

    @Test
    void withoutSession_neitherTheHostNorFirstTimeIsSeen() throws Exception {
        UserAccount org = testData.createUser();
        UserAccount host = testData.createUser();
        UUID id = newEvent(org, Map.of("whatToBring", "Agua y frontal"));
        join(host, id);
        setHost(org, id, host.getUsername()).andExpect(status().isOk());

        mockMvc.perform(get("/api/public/events/" + id))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString(host.getUsername()))))
                .andExpect(content().string(not(containsString("hostUsername"))))
                .andExpect(content().string(not(containsString("firstTime"))));
        mockMvc.perform(get("/api/events/" + id + "/attendees")).andExpect(status().is4xxClientError());
    }

    // ----- primera vez -----

    @Test
    void aNewcomer_isMarked_andOnlyTheOrganizerAndTheHostAreTold() throws Exception {
        UserAccount org = testData.createUser();
        UserAccount host = testData.createUser();
        UserAccount other = testData.createUser();
        UserAccount newcomer = testData.createUser();
        UUID past = newEvent(testData.createUser(), Map.of());
        join(host, past);
        join(other, past);
        startedHoursAgo(past, 30);

        UUID id = newEvent(org, Map.of());
        join(host, id);
        join(other, id);
        setHost(org, id, host.getUsername()).andExpect(status().isOk());
        join(newcomer, id);

        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
            assertThat(firstTimer(org)).isEqualTo(1);
            assertThat(firstTimer(host)).isEqualTo(1);
        });
        assertThat(firstTimer(other)).isZero();
        assertThat(firstTimer(newcomer)).isZero();

        mockMvc.perform(get("/api/events/" + id + "/attendees").with(auth.bearer(other)))
                .andExpect(jsonPath("$.content[?(@.username == '%s')].firstTime", newcomer.getUsername()).value(true))
                .andExpect(jsonPath("$.content[?(@.username == '%s')].firstTime", host.getUsername()).value(false))
                .andExpect(jsonPath("$.content[?(@.username == '%s')].firstTime", org.getUsername()).value(false));
    }

    @Test
    void someoneWhoDidNotGo_orOnlyToFutureOnes_isStillANewcomer() throws Exception {
        UserAccount org = testData.createUser();
        UserAccount didNotGo = testData.createUser();
        UUID past = newEvent(testData.createUser(), Map.of());
        join(didNotGo, past);
        startedHoursAgo(past, 30);
        jdbc.update("""
                UPDATE event_attendees SET attended = false, attended_source = 'SELF', attended_at = now()
                WHERE event_id = (SELECT id FROM events WHERE public_id = ?)
                  AND user_id = ?""", past, didNotGo.getId());
        join(didNotGo, newEvent(testData.createUser(), Map.of())); // another one still to come

        UUID id = newEvent(org, Map.of());
        join(didNotGo, id);

        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertThat(firstTimer(org)).isEqualTo(1));
    }

    @Test
    void fromTheWaitlist_sheIsAnnouncedWhenSheGetsAPlace() throws Exception {
        UserAccount org = testData.createUser();
        UserAccount first = testData.createUser();
        UserAccount waiting = testData.createUser();
        UUID id = newEvent(org, Map.of("capacity", 2));
        join(first, id);
        join(waiting, id).andExpect(jsonPath("$.myStatus").value("WAITLIST"));
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertThat(firstTimer(org)).isEqualTo(1)); // «first» herself

        mockMvc.perform(post("/api/events/" + id + "/leave").with(auth.bearer(first))).andExpect(status().isOk());

        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertThat(firstTimer(org)).isEqualTo(2));
    }

    // ----- Qué saber -----

    @Test
    void whatToKnow_isSaved_editedAndCleared() throws Exception {
        UserAccount org = testData.createUser();
        UUID photo = upload(org);
        Map<String, Object> fields = new HashMap<>();
        fields.put("meetingPointPhotoMediaId", photo.toString());
        fields.put("whatToBring", "  Agua y frontal ");
        fields.put("hasStop", true);
        fields.put("stopNote", "Café al final");
        fields.put("regroupPoint", "En cada cruce");
        UUID id = newEvent(org, fields);

        mockMvc.perform(get("/api/events/" + id).with(auth.bearer(org)))
                .andExpect(jsonPath("$.meetingPointPhotoUrl").value(containsString(photo.toString())))
                .andExpect(jsonPath("$.whatToBring").value("Agua y frontal"))
                .andExpect(jsonPath("$.hasStop").value(true))
                .andExpect(jsonPath("$.stopNote").value("Café al final"))
                .andExpect(jsonPath("$.regroupPoint").value("En cada cruce"));

        Map<String, Object> changes = new HashMap<>();
        changes.put("meetingPointPhotoMediaId", null);
        changes.put("hasStop", false);
        changes.put("whatToBring", "");
        patchEvent(org, id, changes).andExpect(status().isOk())
                .andExpect(jsonPath("$.meetingPointPhotoUrl").isEmpty())
                .andExpect(jsonPath("$.whatToBring").isEmpty())
                .andExpect(jsonPath("$.hasStop").value(false))
                .andExpect(jsonPath("$.stopNote").isEmpty())
                .andExpect(jsonPath("$.regroupPoint").value("En cada cruce"));
        // Nothing references the photo any more: it is gone
        assertThat(jdbc.queryForObject("SELECT count(*) FROM media WHERE id = ?", Integer.class, photo)).isZero();

        Map<String, Object> nullStop = new HashMap<>();
        nullStop.put("hasStop", null);
        patchEvent(org, id, nullStop).andExpect(status().isBadRequest());
    }

    @Test
    void thePhoto_mustBeHers() throws Exception {
        UserAccount org = testData.createUser();
        UUID someoneElses = upload(testData.createUser());
        mockMvc.perform(post("/api/events").with(auth.bearer(org)).contentType(MediaType.APPLICATION_JSON)
                        .content(json(io.github.yagogefaell.asaltamontes.support.TestDataFactory.publishable(eventBody(Map.of("meetingPointPhotoMediaId", someoneElses.toString()))))))
                .andExpect(status().isNotFound());
    }

    // ----- helpers -----

    private Map<String, Object> eventBody(Map<String, Object> extra) {
        Map<String, Object> body = new LinkedHashMap<>(Map.of("title", testData.uniqueName("Quedada"), "type", "MEETUP",
                "timezone", "Europe/Madrid",
                "startsAt", Instant.now().plus(3, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS).toString()));
        body.putAll(extra);
        return body;
    }

    private UUID newEvent(UserAccount organizer, Map<String, Object> extra) throws Exception {
        String response = mockMvc.perform(post("/api/events").with(auth.bearer(organizer))
                        .contentType(MediaType.APPLICATION_JSON).content(json(io.github.yagogefaell.asaltamontes.support.TestDataFactory.publishable(eventBody(extra)))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return UUID.fromString(objectMapper.readTree(response).get("id").asText());
    }

    private ResultActions join(UserAccount user, UUID id) throws Exception {
        return mockMvc.perform(post("/api/events/" + id + "/join").with(auth.bearer(user))).andExpect(status().isOk());
    }

    private ResultActions setHost(UserAccount user, UUID id, String username) throws Exception {
        Map<String, Object> body = new HashMap<>();
        body.put("username", username);
        return mockMvc.perform(put("/api/events/" + id + "/host").with(auth.bearer(user))
                .contentType(MediaType.APPLICATION_JSON).content(json(body)));
    }

    private ResultActions patchEvent(UserAccount user, UUID id, Map<String, Object> changes) throws Exception {
        return mockMvc.perform(patch("/api/events/" + id).with(auth.bearer(user))
                .contentType(MediaType.APPLICATION_JSON).content(json(changes)));
    }

    private UUID upload(UserAccount user) throws Exception {
        String body = mockMvc.perform(multipart("/api/media")
                        .file(new MockMultipartFile("file", "a.jpg", "image/jpeg", ImageFixtures.jpeg(400, 300)))
                        .param("purpose", "EVENT_IMAGE")
                        .with(auth.bearer(user)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return UUID.fromString(objectMapper.readTree(body).get("id").asText());
    }

    private void startedHoursAgo(UUID id, int hours) {
        jdbc.update("UPDATE events SET starts_at = now() - make_interval(hours => ?), ends_at = NULL, duration_min = NULL WHERE public_id = ?",
                hours, id);
    }

    /** Grouped per event while unread (T40c): how many newcomers she was told about. */
    private int firstTimer(UserAccount user) {
        return jdbc.queryForObject("""
                SELECT coalesce(sum(actor_count), 0) FROM notifications WHERE recipient_id = ? AND type = 'EVENT_FIRST_TIMER'""",
                Integer.class, user.getId());
    }

    private int notifications(UserAccount user, String type) {
        return jdbc.queryForObject("SELECT count(*) FROM notifications WHERE recipient_id = ? AND type = ?",
                Integer.class, user.getId(), type);
    }
}
