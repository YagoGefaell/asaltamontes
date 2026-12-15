package io.github.yagogefaell.asaltamontes.event.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

import io.github.yagogefaell.asaltamontes.event.domain.Event;
import io.github.yagogefaell.asaltamontes.event.repository.EventRepository;
import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;

/** BUG-155: an edit that loaded the event before a change of the setting cannot write the old visibility back. */
class EventVisibilitySettingRaceIT extends AbstractIntegrationTest {

    @Autowired private EventRepository eventRepository;
    @Autowired private JdbcTemplate jdbc;

    @Test
    void anEditLoadedBeforeTheSettingChanged_failsInsteadOfWritingTheOldVisibilityBack() throws Exception {
        UserAccount ana = testData.createUser();
        String response = mockMvc.perform(post("/api/events").with(auth.bearer(ana)).contentType(MediaType.APPLICATION_JSON)
                        .content(json(io.github.yagogefaell.asaltamontes.support.TestDataFactory.publishable(Map.of("title", testData.uniqueName("Carrera"), "type", "MEETUP", "timezone", "Europe/Madrid",
                                "startsAt", Instant.now().plus(3, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS).toString())))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        UUID id = UUID.fromString(objectMapper.readTree(response).get("id").asText());
        Long internalId = jdbc.queryForObject("SELECT id FROM events WHERE public_id = ?", Long.class, id);

        // The edit loads the event...
        Event loadedBefore = eventRepository.findById(internalId).orElseThrow();
        // ...meanwhile her setting changes and moves it to friends...
        mockMvc.perform(patch("/api/users/me").with(auth.bearer(ana)).contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("eventVisibility", "FRIENDS")))).andExpect(status().isOk());
        // ...and saving the edit does not open it again
        loadedBefore.setTitle("Cambiada");
        assertThatThrownBy(() -> eventRepository.saveAndFlush(loadedBefore))
                .isInstanceOf(ObjectOptimisticLockingFailureException.class);
        assertThat(jdbc.queryForObject("SELECT visibility FROM events WHERE id = ?", String.class, internalId)).isEqualTo("FRIENDS");
    }
}
