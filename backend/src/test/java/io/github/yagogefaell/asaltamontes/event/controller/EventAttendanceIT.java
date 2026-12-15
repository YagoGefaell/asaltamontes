package io.github.yagogefaell.asaltamontes.event.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.ResultActions;

import io.github.yagogefaell.asaltamontes.community.domain.Community;
import io.github.yagogefaell.asaltamontes.event.domain.Event;
import io.github.yagogefaell.asaltamontes.event.domain.EventType;
import io.github.yagogefaell.asaltamontes.event.domain.EventVisibility;
import io.github.yagogefaell.asaltamontes.event.dto.CreateEventDto;
import io.github.yagogefaell.asaltamontes.event.dto.EventDetailsDto;
import io.github.yagogefaell.asaltamontes.event.repository.EventRepository;
import io.github.yagogefaell.asaltamontes.event.service.AttendeePromoted;
import io.github.yagogefaell.asaltamontes.event.service.EventService;
import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import io.github.yagogefaell.asaltamontes.user.service.BlockService;

/**
 * T15b: joining, waitlist and promotion.
 */
@RecordApplicationEvents
class EventAttendanceIT extends AbstractIntegrationTest {

    @Autowired private EventService eventService;
    @Autowired private EventRepository eventRepository;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private ApplicationEvents applicationEvents;
    @Autowired private BlockService blocks;
    @Autowired private io.github.yagogefaell.asaltamontes.community.service.CommunityService communityService;

    @Test
    void manySimultaneousJoins_neverExceedThePlaces_andTheWaitlistHasNoGaps() throws Exception {
        UserAccount organizer = testData.createUser();
        UUID id = newEvent(organizer, 10, EventVisibility.PUBLIC, null).id();
        List<UserAccount> runners = new ArrayList<>();
        for (int i = 0; i < 100; i++) {
            runners.add(testData.createUser());
        }

        ExecutorService pool = Executors.newFixedThreadPool(16);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<EventDetailsDto>> results = new ArrayList<>();
        for (UserAccount runner : runners) {
            results.add(pool.submit(() -> {
                start.await();
                return eventService.join(id, runner);
            }));
        }
        start.countDown();
        for (Future<EventDetailsDto> result : results) {
            result.get(60, TimeUnit.SECONDS);
        }
        pool.shutdown();

        // The organizer has one of the 10 places
        assertThat(count(id, "GOING")).isEqualTo(10);
        assertThat(eventRepository.currentAttendeeCount(internalId(id))).isEqualTo(10);
        assertThat(count(id, "WAITLIST")).isEqualTo(91);
        List<Integer> positions = jdbcTemplate.queryForList(
                "SELECT waitlist_position FROM event_attendees WHERE event_id = (SELECT id FROM events WHERE public_id = ?) AND status = 'WAITLIST' ORDER BY 1",
                Integer.class, id);
        assertThat(positions).containsExactlyElementsOf(java.util.stream.IntStream.rangeClosed(1, 91).boxed().toList());
    }

    @Test
    void joiningTwice_returnsTheCurrentStatus() throws Exception {
        UserAccount organizer = testData.createUser();
        UserAccount ana = testData.createUser();
        UUID id = newEvent(organizer, 5, EventVisibility.PUBLIC, null).id();

        join(ana, id).andExpect(status().isOk()).andExpect(jsonPath("$.myStatus").value("GOING"));
        join(ana, id).andExpect(status().isOk())
                .andExpect(jsonPath("$.myStatus").value("GOING"))
                .andExpect(jsonPath("$.attendeeCount").value(2));
    }

    @Test
    void whenSomeoneLeaves_theFirstOnTheWaitlistGetsThePlace_andPositionsMoveUp() throws Exception {
        UserAccount organizer = testData.createUser();
        UserAccount going = testData.createUser();
        UserAccount first = testData.createUser();
        UserAccount second = testData.createUser();
        UserAccount third = testData.createUser();
        UUID id = newEvent(organizer, 2, EventVisibility.PUBLIC, null).id();
        join(going, id).andExpect(jsonPath("$.myStatus").value("GOING"));
        join(first, id).andExpect(jsonPath("$.myStatus").value("WAITLIST"));
        join(second, id);
        join(third, id);

        leave(going, id).andExpect(status().isOk()).andExpect(jsonPath("$.myStatus").value("CANCELLED"));

        assertThat(statusOf(id, first)).isEqualTo("GOING");
        assertThat(positionOf(id, second)).isEqualTo(1);
        assertThat(positionOf(id, third)).isEqualTo(2);
        assertThat(eventRepository.currentAttendeeCount(internalId(id))).isEqualTo(2);
        assertThat(applicationEvents.stream(AttendeePromoted.class)
                .filter(e -> e.eventId().equals(internalId(id)) && e.userId().equals(first.getId()))).hasSize(1);

        // Leaving the waitlist closes the gap too
        leave(second, id);
        assertThat(positionOf(id, third)).isEqualTo(1);

        // And one can come back (to the end of the line)
        join(second, id).andExpect(jsonPath("$.myStatus").value("WAITLIST"));
        assertThat(positionOf(id, second)).isEqualTo(2);
    }

    @Test
    void moreCapacity_promotesFromTheWaitlist() throws Exception {
        UserAccount organizer = testData.createUser();
        UserAccount first = testData.createUser();
        UserAccount second = testData.createUser();
        UUID id = newEvent(organizer, 1, EventVisibility.PUBLIC, null).id();
        join(first, id);
        join(second, id);

        mockMvc.perform(patch("/api/events/" + id).with(auth.bearer(organizer))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"capacity\":2}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.attendeeCount").value(2));

        assertThat(statusOf(id, first)).isEqualTo("GOING");
        assertThat(positionOf(id, second)).isEqualTo(1);
    }

    @Test
    void anEditLoadedBeforeSomeoneJoined_doesNotPutTheOldCountBack() throws Exception {
        UserAccount organizer = testData.createUser();
        UserAccount ana = testData.createUser();
        UUID id = newEvent(organizer, 10, EventVisibility.PUBLIC, null).id();
        Event stale = eventRepository.findByPublicId(id).orElseThrow();

        eventService.join(id, ana);
        stale.setTitle("Título nuevo");
        eventRepository.save(stale);

        assertThat(eventRepository.currentAttendeeCount(internalId(id))).isEqualTo(2);
    }

    @Test
    void theOrganizerCannotLeave_andClosedOrHiddenEventsCannotBeJoined() throws Exception {
        UserAccount organizer = testData.createUser();
        UserAccount outsider = testData.createUser();
        UUID id = newEvent(organizer, null, EventVisibility.PUBLIC, null).id();
        Community community = testData.createCommunity(organizer);
        UUID membersOnly = newEvent(organizer, null, EventVisibility.COMMUNITY, community.getPublicId()).id();

        leave(organizer, id).andExpect(status().isConflict());
        join(outsider, membersOnly).andExpect(status().isNotFound());

        mockMvc.perform(post("/api/events/" + id + "/cancel").with(auth.bearer(organizer))).andExpect(status().isOk());
        join(outsider, id).andExpect(status().isConflict()).andExpect(jsonPath("$.detail").value("El evento está cancelado"));

        UUID started = newEvent(organizer, null, EventVisibility.PUBLIC, null).id();
        jdbcTemplate.update("UPDATE events SET starts_at = now() - interval '1 hour' WHERE public_id = ?", started);
        join(outsider, started).andExpect(status().isConflict());
    }

    @Test
    void blockedInEitherDirection_cannotOpenJoinOrDownloadTheEvent_butStaffAndLeavingStillWork() throws Exception {
        UserAccount organizer = testData.createUser();
        UserAccount blockedByHer = testData.createUser();
        UserAccount blockingHer = testData.createUser();
        UserAccount attendee = testData.createUser();
        UUID id = newEvent(organizer, null, EventVisibility.PUBLIC, null).id();
        join(attendee, id).andExpect(status().isOk());
        blocks.block(organizer.getId(), blockedByHer.getUsername());
        blocks.block(blockingHer.getId(), organizer.getUsername());

        for (UserAccount blocked : List.of(blockedByHer, blockingHer)) {
            mockMvc.perform(get("/api/events/" + id).with(auth.bearer(blocked))).andExpect(status().isNotFound());
            mockMvc.perform(get("/api/events/" + id + ".ics").with(auth.bearer(blocked))).andExpect(status().isNotFound());
            mockMvc.perform(get("/api/events/" + id + "/attendees").with(auth.bearer(blocked))).andExpect(status().isNotFound());
            join(blocked, id).andExpect(status().isNotFound());
        }
        assertThat(count(id, "GOING")).isEqualTo(2);

        // Someone already going who gets blocked can still leave her place
        blocks.block(organizer.getId(), attendee.getUsername());
        mockMvc.perform(get("/api/events/" + id).with(auth.bearer(attendee))).andExpect(status().isNotFound());
        leave(attendee, id).andExpect(status().isNoContent());
        assertThat(statusOf(id, attendee)).isEqualTo("CANCELLED");
        // Leaving again: still no body
        leave(attendee, id).andExpect(status().isNoContent());
    }

    @Test
    void communityStaffKeepAccessUnderABlock_inBothDirections_butNotWhenBanned() throws Exception {
        UserAccount owner = testData.createUser();
        Community community = testData.createCommunity(owner);
        UserAccount moderator = testData.createUser();
        UserAccount bannedModerator = testData.createUser();
        for (UserAccount m : List.of(moderator, bannedModerator)) {
            communityService.joinCommunity(community.getPublicId(), m);
            jdbcTemplate.update("UPDATE community_members SET role = 'MODERATOR' WHERE user_account_id = ?", m.getId());
        }
        jdbcTemplate.update("UPDATE community_members SET status = 'BANNED' WHERE user_account_id = ?", bannedModerator.getId());
        UUID ownersEvent = newEvent(owner, null, EventVisibility.PUBLIC, community.getPublicId()).id();
        UUID moderatorsEvent = newEvent(moderator, null, EventVisibility.PUBLIC, community.getPublicId()).id();

        // The organizer blocked the moderator
        blocks.block(owner.getId(), moderator.getUsername());
        mockMvc.perform(get("/api/events/" + ownersEvent).with(auth.bearer(moderator))).andExpect(status().isOk());
        // The moderator blocked the owner (she is staff too: OWNER)
        blocks.block(moderator.getId(), owner.getUsername());
        mockMvc.perform(get("/api/events/" + moderatorsEvent).with(auth.bearer(owner))).andExpect(status().isOk());
        mockMvc.perform(get("/api/events/" + ownersEvent).with(auth.bearer(moderator))).andExpect(status().isOk());

        // A banned moderator is not staff: no exemption
        blocks.block(owner.getId(), bannedModerator.getUsername());
        mockMvc.perform(get("/api/events/" + ownersEvent).with(auth.bearer(bannedModerator))).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/events/" + ownersEvent + ".ics").with(auth.bearer(bannedModerator))).andExpect(status().isNotFound());
    }

    @Test
    void attendees_goingInOrderOfArrival_waitlistByPosition() throws Exception {
        UserAccount organizer = testData.createUser();
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        UserAccount carla = testData.createUser();
        UUID id = newEvent(organizer, 2, EventVisibility.PUBLIC, null).id();
        join(ana, id);
        join(bea, id);
        join(carla, id);

        mockMvc.perform(get("/api/events/" + id + "/attendees").with(auth.bearer(carla)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].username").value(organizer.getUsername()))
                .andExpect(jsonPath("$.content[1].username").value(ana.getUsername()));
        mockMvc.perform(get("/api/events/" + id + "/attendees").param("status", "WAITLIST").with(auth.bearer(organizer)))
                .andExpect(jsonPath("$.content[0].username").value(bea.getUsername()))
                .andExpect(jsonPath("$.content[0].waitlistPosition").value(1))
                .andExpect(jsonPath("$.content[1].username").value(carla.getUsername()))
                .andExpect(jsonPath("$.content[1].waitlistPosition").value(2));
    }

    @Test
    void waitlist_namesAndOrderAreForTheOrganizerOnly_everybodyElseGetsAnEmptyPage() throws Exception {
        UserAccount organizer = testData.createUser();
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        UserAccount carla = testData.createUser();
        UUID id = newEvent(organizer, 2, EventVisibility.PUBLIC, null).id();
        join(ana, id);
        join(bea, id);
        join(carla, id);

        for (UserAccount who : new UserAccount[] { bea, ana, testData.createUser() }) {
            mockMvc.perform(get("/api/events/" + id + "/attendees").param("status", "WAITLIST").with(auth.bearer(who)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.totalElements").value(0))
                    .andExpect(jsonPath("$.content").isEmpty());
        }
        mockMvc.perform(get("/api/events/" + id + "/attendees").param("status", "WAITLIST").with(auth.bearer(organizer)))
                .andExpect(jsonPath("$.totalElements").value(2));
    }

    @Test
    void detail_hasThePublicWaitlistCount_andOnlyMyOwnPosition() throws Exception {
        UserAccount organizer = testData.createUser();
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        UserAccount carla = testData.createUser();
        UserAccount outsider = testData.createUser();
        UUID id = newEvent(organizer, 2, EventVisibility.PUBLIC, null).id();
        join(ana, id);
        join(bea, id);
        join(carla, id);

        mockMvc.perform(get("/api/events/" + id).with(auth.bearer(carla)))
                .andExpect(jsonPath("$.waitlistCount").value(2))
                .andExpect(jsonPath("$.myWaitlistPosition").value(2));
        mockMvc.perform(get("/api/events/" + id).with(auth.bearer(bea)))
                .andExpect(jsonPath("$.myWaitlistPosition").value(1));
        for (UserAccount who : new UserAccount[] { ana, organizer, outsider }) {
            mockMvc.perform(get("/api/events/" + id).with(auth.bearer(who)))
                    .andExpect(jsonPath("$.waitlistCount").value(2))
                    .andExpect(jsonPath("$.myWaitlistPosition").doesNotExist());
        }
        // A suspended account does not count, as it is not in the list either
        jdbcTemplate.update("UPDATE users SET suspended_permanently = true WHERE id = ?", bea.getId());
        mockMvc.perform(get("/api/events/" + id).with(auth.bearer(outsider)))
                .andExpect(jsonPath("$.waitlistCount").value(1));
        jdbcTemplate.update("UPDATE users SET suspended_permanently = false WHERE id = ?", bea.getId());
        // She leaves: positions close up and the count drops
        leave(bea, id).andExpect(status().isOk());
        mockMvc.perform(get("/api/events/" + id).with(auth.bearer(carla)))
                .andExpect(jsonPath("$.waitlistCount").value(1))
                .andExpect(jsonPath("$.myWaitlistPosition").value(1));
    }

    @Test
    void detail_positionBeyondTheFirstFiftyOnTheWaitlist() throws Exception {
        UserAccount organizer = testData.createUser();
        UUID id = newEvent(organizer, 1, EventVisibility.PUBLIC, null).id();
        UserAccount last = null;
        for (int i = 0; i < 55; i++) {
            last = testData.createUser();
            join(last, id).andExpect(status().isOk());
        }
        mockMvc.perform(get("/api/events/" + id).with(auth.bearer(last)))
                .andExpect(jsonPath("$.waitlistCount").value(55))
                .andExpect(jsonPath("$.myWaitlistPosition").value(55));
    }

    @Test
    void attendees_cancelledCannotBeListed() throws Exception {
        UserAccount organizer = testData.createUser();
        UserAccount ana = testData.createUser();
        UUID id = newEvent(organizer, null, EventVisibility.PUBLIC, null).id();
        join(ana, id);
        leave(ana, id).andExpect(status().isOk());

        mockMvc.perform(get("/api/events/" + id + "/attendees").param("status", "CANCELLED").with(auth.bearer(organizer)))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/events/" + id + "/attendees").param("status", "CANCELLED").with(auth.bearer(testData.createUser())))
                .andExpect(status().isBadRequest());
    }

    @Test
    void aFinishedEvent_cannotBeCancelledOrEdited() throws Exception {
        UserAccount organizer = testData.createUser();
        UUID id = newEvent(organizer, null, EventVisibility.PUBLIC, null).id();
        jdbcTemplate.update("UPDATE events SET starts_at = now() - interval '2 days' WHERE public_id = ?", id);

        mockMvc.perform(post("/api/events/" + id + "/cancel").with(auth.bearer(organizer)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("La quedada ya ha terminado"));
        mockMvc.perform(patch("/api/events/" + id).with(auth.bearer(organizer))
                        .contentType("application/json").content("{\"title\":\"Resucitada\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("La quedada ya ha terminado"));
        assertThat(jdbcTemplate.queryForObject("SELECT status FROM events WHERE public_id = ?", String.class, id))
                .isNotEqualTo("CANCELLED");
    }

    private EventDetailsDto newEvent(UserAccount organizer, Integer capacity, EventVisibility visibility, UUID communityId) {
        return eventService.create(io.github.yagogefaell.asaltamontes.support.TestDataFactory.publishable(new CreateEventDto(
                testData.uniqueName("Quedada"), null, EventType.MEETUP, Instant.now().plus(3, ChronoUnit.DAYS), null,
                "Europe/Madrid", "Parking", null, null, "Vigo", null, null, capacity, visibility, communityId)), organizer);
    }

    private ResultActions join(UserAccount user, UUID id) throws Exception {
        return mockMvc.perform(post("/api/events/" + id + "/join").with(auth.bearer(user)));
    }

    private ResultActions leave(UserAccount user, UUID id) throws Exception {
        return mockMvc.perform(post("/api/events/" + id + "/leave").with(auth.bearer(user)));
    }

    private int count(UUID id, String status) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM event_attendees WHERE event_id = (SELECT id FROM events WHERE public_id = ?) AND status = ?", Integer.class, id, status);
    }

    private String statusOf(UUID id, UserAccount user) {
        return jdbcTemplate.queryForObject(
                "SELECT status FROM event_attendees WHERE event_id = (SELECT id FROM events WHERE public_id = ?) AND user_id = ?", String.class, id, user.getId());
    }

    private Integer positionOf(UUID id, UserAccount user) {
        return jdbcTemplate.queryForObject(
                "SELECT waitlist_position FROM event_attendees WHERE event_id = (SELECT id FROM events WHERE public_id = ?) AND user_id = ?", Integer.class, id, user.getId());
    }

    private Long internalId(UUID publicId) {
        return jdbcTemplate.queryForObject("SELECT id FROM events WHERE public_id = ?", Long.class, publicId);
    }
}
