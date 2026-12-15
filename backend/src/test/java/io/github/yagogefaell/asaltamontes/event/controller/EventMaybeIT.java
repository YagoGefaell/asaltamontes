package io.github.yagogefaell.asaltamontes.event.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;

import io.github.yagogefaell.asaltamontes.event.domain.EventType;
import io.github.yagogefaell.asaltamontes.event.domain.EventVisibility;
import io.github.yagogefaell.asaltamontes.event.dto.CreateEventDto;
import io.github.yagogefaell.asaltamontes.event.maintenance.EventReminderJob;
import io.github.yagogefaell.asaltamontes.event.service.EventService;
import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;

/** T62a (A-3): «Puede que sí» takes no place, gives no chat, gets only the 24 h reminder and is counted apart. */
class EventMaybeIT extends AbstractIntegrationTest {

    @Autowired private EventService eventService;
    @Autowired private EventReminderJob reminderJob;
    @Autowired private JdbcTemplate jdbc;

    @Test
    void maybe_takesNoPlace_evenWhenFull_isCountedApart_andIsIdempotent() throws Exception {
        UserAccount organizer = testData.createUser();
        UserAccount going = testData.createUser();
        UserAccount ana = testData.createUser();
        UUID id = newEvent(organizer, 2);
        join(going, id).andExpect(jsonPath("$.myStatus").value("GOING"));

        maybe(ana, id).andExpect(status().isOk())
                .andExpect(jsonPath("$.myStatus").value("MAYBE"))
                .andExpect(jsonPath("$.attendeeCount").value(2))
                .andExpect(jsonPath("$.maybeCount").value(1))
                .andExpect(jsonPath("$.myWaitlistPosition").doesNotExist());
        maybe(ana, id).andExpect(status().isOk()).andExpect(jsonPath("$.maybeCount").value(1));
        // Everybody sees the count, not only her
        mockMvc.perform(get("/api/events/" + id).with(auth.bearer(going))).andExpect(jsonPath("$.maybeCount").value(1));
    }

    @Test
    void fromMaybe_joiningFollowsThePlacesAndTheWaitlist() throws Exception {
        UserAccount organizer = testData.createUser();
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        UUID id = newEvent(organizer, 2);
        maybe(ana, id);
        maybe(bea, id);

        join(ana, id).andExpect(jsonPath("$.myStatus").value("GOING")).andExpect(jsonPath("$.maybeCount").value(1));
        join(bea, id).andExpect(jsonPath("$.myStatus").value("WAITLIST")).andExpect(jsonPath("$.myWaitlistPosition").value(1))
                .andExpect(jsonPath("$.maybeCount").value(0));
    }

    @Test
    void goingToMaybe_givesThePlaceToTheWaitlist_andLeavesTheChat() throws Exception {
        UserAccount organizer = testData.createUser();
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        UUID id = newEvent(organizer, 2);
        join(ana, id);
        join(bea, id).andExpect(jsonPath("$.myStatus").value("WAITLIST"));
        assertThat(inChat(id, ana)).isTrue();

        maybe(ana, id).andExpect(jsonPath("$.myStatus").value("MAYBE")).andExpect(jsonPath("$.attendeeCount").value(2));

        assertThat(statusOf(id, bea)).isEqualTo("GOING");
        assertThat(inChat(id, ana)).isFalse();
        assertThat(inChat(id, bea)).isTrue();
        mockMvc.perform(get("/api/events/" + id + "/chat").with(auth.bearer(ana))).andExpect(status().isNotFound());
    }

    @Test
    void waitlistToMaybe_closesTheGap_andLeavingFromMaybeTouchesNothing() throws Exception {
        UserAccount organizer = testData.createUser();
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        UserAccount cris = testData.createUser();
        UUID id = newEvent(organizer, 1);
        join(ana, id);
        join(bea, id);
        assertThat(positionOf(id, bea)).isEqualTo(2);

        maybe(ana, id).andExpect(jsonPath("$.myWaitlistPosition").doesNotExist());
        assertThat(positionOf(id, bea)).isEqualTo(1);

        maybe(cris, id);
        leave(cris, id).andExpect(status().isOk()).andExpect(jsonPath("$.myStatus").value("CANCELLED"))
                .andExpect(jsonPath("$.attendeeCount").value(1)).andExpect(jsonPath("$.maybeCount").value(1));
        assertThat(positionOf(id, bea)).isEqualTo(1);
    }

    @Test
    void theOrganizerCannot_andClosedEventsCannotBeMaybe() throws Exception {
        UserAccount organizer = testData.createUser();
        UserAccount ana = testData.createUser();
        UUID id = newEvent(organizer, null);
        maybe(organizer, id).andExpect(status().isConflict());

        mockMvc.perform(post("/api/events/" + id + "/cancel").with(auth.bearer(organizer))).andExpect(status().isOk());
        maybe(ana, id).andExpect(status().isConflict());
        maybe(ana, UUID.randomUUID()).andExpect(status().isNotFound());
    }

    @Test
    void maybeList_showsNamesLikeThoseGoing() throws Exception {
        UserAccount organizer = testData.createUser();
        UserAccount ana = testData.createUser();
        UserAccount viewer = testData.createUser();
        UUID id = newEvent(organizer, null);
        maybe(ana, id);

        mockMvc.perform(get("/api/events/" + id + "/attendees").param("status", "MAYBE").with(auth.bearer(viewer)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].username").value(ana.getUsername()))
                .andExpect(jsonPath("$.content.length()").value(1));
        mockMvc.perform(get("/api/events/" + id + "/attendees").with(auth.bearer(viewer)))
                .andExpect(jsonPath("$.content.length()").value(1)); // only the organizer goes
    }

    @Test
    void listings_carryHerMaybe() throws Exception {
        UserAccount organizer = testData.createUser();
        UserAccount ana = testData.createUser();
        UUID id = newEvent(organizer, null);
        maybe(ana, id);
        mockMvc.perform(get("/api/users/" + organizer.getUsername() + "/events").with(auth.bearer(ana)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[?(@.id == '" + id + "')].myStatus").value("MAYBE"));
    }

    @Test
    void maybe_getsTheReminderOfTheDayBefore_butNotTheOneOfTwoHours() throws Exception {
        UserAccount organizer = testData.createUser();
        UserAccount ana = testData.createUser();
        UUID id = newEvent(organizer, null);
        maybe(ana, id);

        // The job is global: events of other tests in the same window are claimed too, so only this one is checked
        jdbc.update("UPDATE events SET starts_at = now() + interval '23 hours 30 minutes' WHERE public_id = ?", id);
        assertThat(reminderJob.run(Instant.now())).isPositive();
        awaitReminders(ana, 1);

        jdbc.update("UPDATE events SET starts_at = now() + interval '90 minutes' WHERE public_id = ?", id);
        assertThat(reminderJob.run(Instant.now())).isPositive();
        awaitReminders(organizer, 2);
        Thread.sleep(300);
        assertThat(reminders(ana)).isEqualTo(1);
    }

    @Test
    void cancelling_tellsMaybeToo() throws Exception {
        UserAccount organizer = testData.createUser();
        UserAccount ana = testData.createUser();
        UUID id = newEvent(organizer, null);
        maybe(ana, id);
        mockMvc.perform(post("/api/events/" + id + "/cancel").with(auth.bearer(organizer))
                .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"Lluvia\"}")).andExpect(status().isOk());
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM notifications WHERE recipient_id = ? AND type = 'EVENT_CANCELLED'", Integer.class, ana.getId()))
                .isEqualTo(1));
    }

    private UUID newEvent(UserAccount organizer, Integer capacity) {
        return eventService.create(io.github.yagogefaell.asaltamontes.support.TestDataFactory.publishable(new CreateEventDto(
                testData.uniqueName("Quedada"), null, EventType.MEETUP, Instant.now().plus(3, ChronoUnit.DAYS), null,
                "Europe/Madrid", "Parking", null, null, "Vigo", null, null, capacity, EventVisibility.PUBLIC, null)), organizer).id();
    }

    private ResultActions maybe(UserAccount user, UUID id) throws Exception {
        return mockMvc.perform(post("/api/events/" + id + "/maybe").with(auth.bearer(user)));
    }

    private ResultActions join(UserAccount user, UUID id) throws Exception {
        return mockMvc.perform(post("/api/events/" + id + "/join").with(auth.bearer(user)));
    }

    private ResultActions leave(UserAccount user, UUID id) throws Exception {
        return mockMvc.perform(post("/api/events/" + id + "/leave").with(auth.bearer(user)));
    }

    private String statusOf(UUID id, UserAccount user) {
        return jdbc.queryForObject("SELECT status FROM event_attendees WHERE event_id = (SELECT id FROM events WHERE public_id = ?) AND user_id = ?",
                String.class, id, user.getId());
    }

    private Integer positionOf(UUID id, UserAccount user) {
        return jdbc.queryForObject("SELECT waitlist_position FROM event_attendees WHERE event_id = (SELECT id FROM events WHERE public_id = ?) AND user_id = ?",
                Integer.class, id, user.getId());
    }

    private boolean inChat(UUID id, UserAccount user) {
        return jdbc.queryForObject("""
                SELECT count(*) > 0 FROM conversation_participants p JOIN conversations c ON c.id = p.conversation_id
                WHERE c.managed_by = 'EVENT' AND c.managed_ref_id = (SELECT id FROM events WHERE public_id = ?) AND p.user_id = ?
                """, Boolean.class, id, user.getId());
    }

    private int reminders(UserAccount user) {
        return jdbc.queryForObject("SELECT count(*) FROM notifications WHERE recipient_id = ? AND type = 'EVENT_REMINDER'",
                Integer.class, user.getId());
    }

    private void awaitReminders(UserAccount user, int expected) {
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertThat(reminders(user)).isEqualTo(expected));
    }
}
