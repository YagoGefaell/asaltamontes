package io.github.yagogefaell.asaltamontes.event.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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
import org.springframework.test.web.servlet.ResultActions;

import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.support.TestDataFactory;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import io.github.yagogefaell.asaltamontes.user.service.BlockService;

/** T88 «Avisar a las apuntadas»: who sends it, who gets it, the chat and the limit per event. */
class EventNoticeIT extends AbstractIntegrationTest {

    @Autowired private JdbcTemplate jdbc;
    @Autowired private BlockService blocks;

    @Test
    void theOrganizersNotice_reachesThePeopleGoing_evenWithTheChatMuted_andStaysInTheChat() throws Exception {
        UserAccount org = testData.createUser();
        UserAccount going = testData.createUser();
        UserAccount muted = testData.createUser();
        UserAccount maybe = testData.createUser();
        UserAccount stranger = testData.createUser();
        UUID id = newEvent(org, Map.of());
        join(going, id);
        join(muted, id);
        mockMvc.perform(post("/api/events/" + id + "/maybe").with(auth.bearer(maybe))).andExpect(status().isOk());
        UUID chat = UUID.fromString(objectMapper.readTree(mockMvc.perform(get("/api/events/" + id + "/chat").with(auth.bearer(muted)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).get("conversationId").asText());
        mockMvc.perform(put("/api/conversations/" + chat + "/mute").with(auth.bearer(muted))).andExpect(status().isOk());

        send(org, id, "PLACE", "Nos vemos\n en la fuente").andExpect(status().isOk())
                .andExpect(jsonPath("$.remaining").value(2));

        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
            assertThat(notices(going)).isEqualTo(1);
            assertThat(notices(muted)).isEqualTo(1);
        });
        assertThat(notices(org)).isZero();
        assertThat(notices(maybe)).isZero();
        assertThat(notices(stranger)).isZero();
        assertThat(jdbc.queryForObject("""
                SELECT payload ->> 'note' FROM notifications WHERE recipient_id = ? AND type = 'EVENT_NOTICE'""",
                String.class, going.getId())).isEqualTo("Nos vemos en la fuente");

        assertThat(jdbc.queryForObject("""
                SELECT m.content FROM messages m JOIN conversations c ON c.id = m.conversation_id
                WHERE c.public_id = ? AND m.type = 'SYSTEM' AND m.system_payload ->> 'action' = 'EVENT_NOTICE'""",
                String.class, chat)).isEqualTo("Cambio de lugar: Nos vemos en la fuente");
    }

    @Test
    void onlyWhoCanEditTheEvent_sendsIt() throws Exception {
        UserAccount org = testData.createUser();
        UserAccount going = testData.createUser();
        UserAccount stranger = testData.createUser();
        UUID id = newEvent(org, Map.of());
        join(going, id);

        send(going, id, "RAIN", null).andExpect(status().isForbidden());
        send(stranger, id, "RAIN", null).andExpect(status().isForbidden());
        send(org, UUID.randomUUID(), "RAIN", null).andExpect(status().isNotFound());
        mockMvc.perform(post("/api/events/" + id + "/notices").contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("template", "RAIN")))).andExpect(status().isUnauthorized());
        Thread.sleep(300);
        assertThat(notices(going)).isZero();
    }

    @Test
    void atMostThreePerEvent() throws Exception {
        UserAccount org = testData.createUser();
        UUID id = newEvent(org, Map.of());

        send(org, id, "DELAY", null).andExpect(status().isOk()).andExpect(jsonPath("$.remaining").value(2));
        send(org, id, "RAIN", null).andExpect(status().isOk()).andExpect(jsonPath("$.remaining").value(1));
        send(org, id, "PLACE", "  ").andExpect(status().isOk()).andExpect(jsonPath("$.remaining").value(0));
        send(org, id, "DELAY", null).andExpect(status().isConflict());
    }

    @Test
    void notOnACancelledEventNorADraft_andTheBodyIsChecked() throws Exception {
        UserAccount org = testData.createUser();
        UUID cancelled = newEvent(org, Map.of());
        mockMvc.perform(post("/api/events/" + cancelled + "/cancel").with(auth.bearer(org))
                .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"Viento\"}")).andExpect(status().isOk());
        send(org, cancelled, "RAIN", null).andExpect(status().isConflict());

        UUID draft = UUID.fromString(objectMapper.readTree(mockMvc.perform(post("/api/events").with(auth.bearer(org))
                        .contentType(MediaType.APPLICATION_JSON).content(json(eventBody(Map.of("publish", false)))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asText());
        send(org, draft, "RAIN", null).andExpect(status().isConflict());

        UUID id = newEvent(org, Map.of());
        send(org, id, null, null).andExpect(status().isBadRequest());
        send(org, id, "SNOW", null).andExpect(status().isBadRequest());
        send(org, id, "RAIN", "x".repeat(201)).andExpect(status().isBadRequest());
    }

    @Test
    void someoneBlockedWithTheOrganizer_isNotTold() throws Exception {
        UserAccount org = testData.createUser();
        UserAccount going = testData.createUser();
        UserAccount blocked = testData.createUser();
        UUID id = newEvent(org, Map.of());
        join(going, id);
        join(blocked, id);
        blocks.block(blocked.getId(), org.getUsername());

        send(org, id, "RAIN", null).andExpect(status().isOk());

        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertThat(notices(going)).isEqualTo(1));
        assertThat(notices(blocked)).isZero();
    }

    private ResultActions send(UserAccount user, UUID id, String template, String note) throws Exception {
        Map<String, Object> body = new HashMap<>();
        body.put("template", template);
        body.put("note", note);
        return mockMvc.perform(post("/api/events/" + id + "/notices").with(auth.bearer(user))
                .contentType(MediaType.APPLICATION_JSON).content(json(body)));
    }

    private Map<String, Object> eventBody(Map<String, Object> extra) {
        Map<String, Object> body = new LinkedHashMap<>(Map.of("title", testData.uniqueName("Quedada"), "type", "MEETUP",
                "timezone", "Europe/Madrid",
                "startsAt", Instant.now().plus(3, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS).toString()));
        body.putAll(extra);
        return body;
    }

    private UUID newEvent(UserAccount organizer, Map<String, Object> extra) throws Exception {
        String response = mockMvc.perform(post("/api/events").with(auth.bearer(organizer))
                        .contentType(MediaType.APPLICATION_JSON).content(json(TestDataFactory.publishable(eventBody(extra)))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return UUID.fromString(objectMapper.readTree(response).get("id").asText());
    }

    private void join(UserAccount user, UUID id) throws Exception {
        mockMvc.perform(post("/api/events/" + id + "/join").with(auth.bearer(user))).andExpect(status().isOk());
    }

    private int notices(UserAccount user) {
        return jdbc.queryForObject("SELECT count(*) FROM notifications WHERE recipient_id = ? AND type = 'EVENT_NOTICE'",
                Integer.class, user.getId());
    }
}
