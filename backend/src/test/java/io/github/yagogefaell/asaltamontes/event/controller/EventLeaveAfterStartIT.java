package io.github.yagogefaell.asaltamontes.event.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;

import io.github.yagogefaell.asaltamontes.event.maintenance.EventAttendanceJob;
import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;

/** BUG-154: leaving an event under way moves nobody up from the waitlist, and once it is over there is nothing to leave. */
class EventLeaveAfterStartIT extends AbstractIntegrationTest {

    @Autowired private EventAttendanceJob attendanceJob;
    @Autowired private JdbcTemplate jdbc;

    @Test
    void leavingAnEventUnderWay_movesNobodyUp() throws Exception {
        UserAccount org = testData.createUser();
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        UUID id = newEvent(org, 2);
        join(ana, id).andExpect(jsonPath("$.myStatus").value("GOING"));
        join(bea, id).andExpect(jsonPath("$.myStatus").value("WAITLIST"));
        jdbc.update("UPDATE events SET starts_at = now() - interval '1 hour' WHERE public_id = ?", id);

        leave(ana, id).andExpect(status().isOk()).andExpect(jsonPath("$.myStatus").value("CANCELLED"));

        mockMvc.perform(get("/api/events/" + id).with(auth.bearer(bea))).andExpect(jsonPath("$.myStatus").value("WAITLIST"));
    }

    @Test
    void beforeItStarts_leaving_stillMovesTheNextOneUp() throws Exception {
        UserAccount org = testData.createUser();
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        UUID id = newEvent(org, 2);
        join(ana, id).andExpect(status().isOk());
        join(bea, id).andExpect(jsonPath("$.myStatus").value("WAITLIST"));

        leave(ana, id).andExpect(status().isOk());

        mockMvc.perform(get("/api/events/" + id).with(auth.bearer(bea))).andExpect(jsonPath("$.myStatus").value("GOING"));
    }

    @Test
    void onceItWasCelebrated_thereIsNothingToLeave() throws Exception {
        UserAccount org = testData.createUser();
        UserAccount ana = testData.createUser();
        UUID id = newEvent(org, null);
        join(ana, id).andExpect(status().isOk());
        jdbc.update("UPDATE events SET starts_at = now() - interval '4 hours', ends_at = NULL, duration_min = NULL WHERE public_id = ?", id);
        attendanceJob.run(Instant.now());

        leave(ana, id).andExpect(status().isConflict());
    }

    private UUID newEvent(UserAccount organizer, Integer capacity) throws Exception {
        Map<String, Object> body = new java.util.LinkedHashMap<>(Map.of("title", testData.uniqueName("Salir"), "type", "MEETUP",
                "timezone", "Europe/Madrid",
                "startsAt", Instant.now().plus(3, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS).toString()));
        if (capacity != null) {
            body.put("capacity", capacity);
        }
        String response = mockMvc.perform(post("/api/events").with(auth.bearer(organizer))
                        .contentType(MediaType.APPLICATION_JSON).content(json(io.github.yagogefaell.asaltamontes.support.TestDataFactory.publishable(body))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return UUID.fromString(objectMapper.readTree(response).get("id").asText());
    }

    private ResultActions join(UserAccount user, UUID id) throws Exception {
        return mockMvc.perform(post("/api/events/" + id + "/join").with(auth.bearer(user)));
    }

    private ResultActions leave(UserAccount user, UUID id) throws Exception {
        return mockMvc.perform(post("/api/events/" + id + "/leave").with(auth.bearer(user)));
    }
}
