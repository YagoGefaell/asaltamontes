package io.github.yagogefaell.asaltamontes.event.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;

import io.github.yagogefaell.asaltamontes.community.domain.Community;
import io.github.yagogefaell.asaltamontes.event.domain.EventType;
import io.github.yagogefaell.asaltamontes.event.domain.EventVisibility;
import io.github.yagogefaell.asaltamontes.event.dto.CreateEventDto;
import io.github.yagogefaell.asaltamontes.event.maintenance.EventReminderJob;
import io.github.yagogefaell.asaltamontes.event.service.EventService;
import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.support.TestDataFactory;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;

/**
 * BUG-192: the events of a suspended organizer are hidden while the suspension lasts, as those of an account pending
 * deletion (T24c) and as the public link already does. BUG-193: an account that is suspended or asks to be deleted
 * leaves the open events she goes to or waits for, so the places and the count match the list of attendees.
 */
class InactiveAccountsInEventsIT extends AbstractIntegrationTest {

    @Autowired private EventService eventService;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private EventReminderJob reminderJob;

    private UUID createEvent(UserAccount organizer, Community community, String title, Integer capacity) {
        return createEvent(organizer, community, title, capacity, Instant.now().plus(3, ChronoUnit.DAYS));
    }

    private UUID createEvent(UserAccount organizer, Community community, String title, Integer capacity, Instant startsAt) {
        return eventService.create(TestDataFactory.publishable(new CreateEventDto(title, null, EventType.MEETUP,
                startsAt, null, "Europe/Madrid", "Parking", null, null, "Vigo", null, null,
                capacity, EventVisibility.PUBLIC, community == null ? null : community.getPublicId())), organizer).id();
    }

    private void join(UserAccount user, UUID eventId) throws Exception {
        mockMvc.perform(post("/api/events/" + eventId + "/join").with(auth.bearer(user))).andExpect(status().isOk());
    }

    @Test
    void eventsOfASuspendedOrganizer_areHiddenWhileTheSuspensionLasts() throws Exception {
        UserAccount viewer = testData.createUser();
        UserAccount permanent = testData.createUser();
        UserAccount temporary = testData.createUser();
        UserAccount expired = testData.createUser();
        UUID[] ids = new UUID[3];
        String[] titles = new String[3];
        UserAccount[] organizers = {permanent, temporary, expired};
        for (int i = 0; i < organizers.length; i++) {
            // In a community of hers that the viewer joined: «Próximas cerca de ti» shows it without a zone
            Community community = testData.createCommunity(organizers[i]);
            mockMvc.perform(post("/api/communities/" + community.getPublicId() + "/join").with(auth.bearer(viewer)))
                    .andExpect(status().isCreated());
            titles[i] = testData.uniqueName("Quedada");
            ids[i] = createEvent(organizers[i], community, titles[i], null);
        }
        jdbc.update("UPDATE users SET suspended_permanently = true WHERE id = ?", permanent.getId());
        jdbc.update("UPDATE users SET suspended_until = ? WHERE id = ?", LocalDateTime.now().plusDays(2), temporary.getId());
        jdbc.update("UPDATE users SET suspended_until = ? WHERE id = ?", LocalDateTime.now().minusDays(1), expired.getId());

        for (int i = 0; i < 2; i++) {
            mockMvc.perform(get("/api/events/" + ids[i]).with(auth.bearer(viewer))).andExpect(status().isNotFound());
            mockMvc.perform(post("/api/events/" + ids[i] + "/join").with(auth.bearer(viewer))).andExpect(status().isNotFound());
            mockMvc.perform(post("/api/events/" + ids[i] + "/maybe").with(auth.bearer(viewer))).andExpect(status().isNotFound());
            mockMvc.perform(get("/api/events").param("q", titles[i]).with(auth.bearer(viewer)))
                    .andExpect(jsonPath("$.content[*].title").value(not(hasItem(titles[i]))));
            mockMvc.perform(get("/api/events/upcoming-near").with(auth.bearer(viewer)))
                    .andExpect(jsonPath("$.events[*].title").value(not(hasItem(titles[i]))));
        }
        // A suspension that already ended hides nothing
        mockMvc.perform(get("/api/events/" + ids[2]).with(auth.bearer(viewer))).andExpect(status().isOk());
        mockMvc.perform(get("/api/events").param("q", titles[2]).with(auth.bearer(viewer)))
                .andExpect(jsonPath("$.content[*].title").value(hasItem(titles[2])));
        mockMvc.perform(get("/api/events/upcoming-near").with(auth.bearer(viewer)))
                .andExpect(jsonPath("$.events[*].title").value(hasItem(titles[2])));
        join(viewer, ids[2]);
    }

    @Test
    void suspendedOrLeavingAccounts_freeTheirPlaces_andTheCountMatchesTheList() throws Exception {
        UserAccount admin = testData.createUser();
        jdbc.update("UPDATE users SET role = 'ADMIN' WHERE id = ?", admin.getId());
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        UserAccount carla = testData.createUser();
        UserAccount dana = testData.createUser();
        UserAccount eva = testData.createUser();
        UserAccount waiting = testData.createUser();
        // 3 places: the organizer, bea and carla; dana and the other one wait
        UUID eventId = createEvent(ana, null, testData.uniqueName("Quedada"), 3);
        join(bea, eventId);
        join(carla, eventId);
        join(dana, eventId);
        join(waiting, eventId);

        // Suspended: her place goes to the first on the waitlist
        mockMvc.perform(post("/api/admin/users/" + bea.getUsername() + "/suspend").with(auth.bearer(admin))
                .contentType(MediaType.APPLICATION_JSON).content("{\"days\":7}")).andExpect(status().isNoContent());
        // Asks to delete her account: her waitlist place goes too
        mockMvc.perform(post("/api/users/me/deletion").with(auth.bearer(waiting)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"password\":\"" + TestDataFactory.DEFAULT_PASSWORD + "\"}")).andExpect(status().isAccepted());
        // And so does a going one
        mockMvc.perform(post("/api/users/me/deletion").with(auth.bearer(carla)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"password\":\"" + TestDataFactory.DEFAULT_PASSWORD + "\"}")).andExpect(status().isAccepted());

        mockMvc.perform(get("/api/events/" + eventId).with(auth.bearer(eva)))
                .andExpect(jsonPath("$.attendeeCount").value(2))
                .andExpect(jsonPath("$.waitlistCount").value(0));
        mockMvc.perform(get("/api/events/" + eventId + "/attendees").with(auth.bearer(eva)))
                .andExpect(jsonPath("$.content[*].username", containsInAnyOrder(ana.getUsername(), dana.getUsername())))
                .andExpect(jsonPath("$.totalElements").value(2));
        // A free place, as the list says
        mockMvc.perform(post("/api/events/" + eventId + "/join").with(auth.bearer(eva)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.myStatus").value("GOING"));
    }

    @Test
    void eventsOfAnInactiveOrganizer_getNoReminders() {
        UserAccount permanent = testData.createUser();
        UserAccount temporary = testData.createUser();
        UserAccount leaving = testData.createUser();
        UserAccount expired = testData.createUser();
        UserAccount[] organizers = {permanent, temporary, leaving, expired};
        UUID[] ids = new UUID[organizers.length];
        for (int i = 0; i < organizers.length; i++) {
            // Inside the window of the reminder of the day before
            ids[i] = createEvent(organizers[i], null, testData.uniqueName("Quedada"), null,
                    Instant.now().plus(23, ChronoUnit.HOURS).plus(30, ChronoUnit.MINUTES));
        }
        jdbc.update("UPDATE users SET suspended_permanently = true WHERE id = ?", permanent.getId());
        jdbc.update("UPDATE users SET suspended_until = ? WHERE id = ?", LocalDateTime.now().plusDays(2), temporary.getId());
        jdbc.update("UPDATE users SET deletion_requested_at = ? WHERE id = ?", LocalDateTime.now(), leaving.getId());
        jdbc.update("UPDATE users SET suspended_until = ? WHERE id = ?", LocalDateTime.now().minusDays(1), expired.getId());

        reminderJob.run(Instant.now());

        for (int i = 0; i < 3; i++) {
            assertThat(reminderSentAt(ids[i])).as("organizer %d", i).isNull();
        }
        // A suspension that already ended stops nothing
        assertThat(reminderSentAt(ids[3])).isNotNull();
    }

    private Object reminderSentAt(UUID eventId) {
        return jdbc.queryForObject("SELECT reminder_24h_sent_at FROM events WHERE public_id = ?", Object.class, eventId);
    }
}
