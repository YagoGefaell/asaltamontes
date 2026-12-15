package io.github.yagogefaell.asaltamontes.event.controller;

import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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

import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import io.github.yagogefaell.asaltamontes.user.service.BlockService;

/** T79c: the celebrated events that still wait for her «¿Fuiste?», for the card on Home. */
class PendingAttendanceIT extends AbstractIntegrationTest {

    @Autowired private JdbcTemplate jdbc;
    @Autowired private BlockService blockService;

    @Test
    void onlyTheOnesSheWasGoingTo_celebrated_unanswered_open_andVisible() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount org = testData.createUser();
        UUID waiting = going(ana, org, "Sin contestar", 1);
        UUID answered = going(ana, org, "Contestada", 1);
        UUID markedByOrganizer = going(ana, org, "Marcada por la organizadora", 1);
        UUID tooOld = going(ana, org, "De hace ocho días", 8);
        UUID cancelled = going(ana, org, "Cancelada", 1);
        UUID notCelebrated = create(org, "Aún no");
        join(ana, notCelebrated);
        UUID maybe = create(org, "Puede que sí");
        mockMvc.perform(post("/api/events/" + maybe + "/maybe").with(auth.bearer(ana))).andExpect(status().isOk());
        celebrate(maybe, 1);
        UserAccount blocker = testData.createUser();
        going(ana, blocker, "De quien me bloquea", 1);
        blockService.block(blocker.getId(), ana.getUsername());

        mockMvc.perform(put("/api/events/" + answered + "/attendance").with(auth.bearer(ana))
                .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("attended", true)))).andExpect(status().isOk());
        mockMvc.perform(put("/api/events/" + markedByOrganizer + "/attendees/" + ana.getUsername() + "/attendance").with(auth.bearer(org))
                .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("attended", false)))).andExpect(status().isNoContent());
        jdbc.update("UPDATE events SET status = 'CANCELLED', cancelled_at = now() WHERE public_id = ?", cancelled);

        pending(ana).andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id").value(contains(waiting.toString())))
                .andExpect(jsonPath("$[0].title").value("Sin contestar"))
                .andExpect(jsonPath("$[0].timezone").value("Europe/Madrid"));
    }

    @Test
    void atMostThree_theMostRecentFirst() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount org = testData.createUser();
        going(ana, org, "Hace cuatro días", 4);
        UUID one = going(ana, org, "Hace un día", 1);
        UUID three = going(ana, org, "Hace tres días", 3);
        UUID two = going(ana, org, "Hace dos días", 2);

        pending(ana).andExpect(jsonPath("$[*].id").value(contains(one.toString(), two.toString(), three.toString())));
        mockMvc.perform(get("/api/events/attendance/pending")).andExpect(status().isUnauthorized());
    }

    /** She goes to an event of {@code org} celebrated {@code daysAgo} days ago. */
    private UUID going(UserAccount user, UserAccount org, String title, int daysAgo) throws Exception {
        UUID id = create(org, title);
        join(user, id);
        celebrate(id, daysAgo);
        return id;
    }

    private void celebrate(UUID id, int daysAgo) {
        jdbc.update("""
                UPDATE events SET starts_at = now() - make_interval(days => ?) - interval '4 hours',
                                  celebrated_at = now() - make_interval(days => ?) WHERE public_id = ?""", daysAgo, daysAgo, id);
    }

    private UUID create(UserAccount org, String title) throws Exception {
        String response = mockMvc.perform(post("/api/events").with(auth.bearer(org)).contentType(MediaType.APPLICATION_JSON)
                        .content(json(io.github.yagogefaell.asaltamontes.support.TestDataFactory.publishable(Map.of("title", title, "type", "MEETUP", "timezone", "Europe/Madrid",
                                "startsAt", Instant.now().plus(3, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS).toString())))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return UUID.fromString(objectMapper.readTree(response).get("id").asText());
    }

    private void join(UserAccount user, UUID id) throws Exception {
        mockMvc.perform(post("/api/events/" + id + "/join").with(auth.bearer(user))).andExpect(status().isOk());
    }

    private ResultActions pending(UserAccount user) throws Exception {
        return mockMvc.perform(get("/api/events/attendance/pending").with(auth.bearer(user)));
    }
}
