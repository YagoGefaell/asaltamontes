package io.github.yagogefaell.asaltamontes.event.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CyclicBarrier;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;

import io.github.yagogefaell.asaltamontes.community.domain.Community;
import io.github.yagogefaell.asaltamontes.community.service.CommunityService;
import io.github.yagogefaell.asaltamontes.event.maintenance.EventAttendanceJob;
import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;

/** T79a (D-063): «¿Fuiste?», who is asked, who answers, who marks, for how long, and who sees who went. */
class EventAttendanceConfirmationIT extends AbstractIntegrationTest {

    @Autowired private EventAttendanceJob attendanceJob;
    @Autowired private CommunityService communityService;
    @Autowired private JdbcTemplate jdbc;

    @Test
    void whenItIsCelebrated_onlyThoseGoingAreAsked_once() throws Exception {
        UserAccount org = testData.createUser();
        UserAccount going = testData.createUser();
        UserAccount maybe = testData.createUser();
        UserAccount waitlisted = testData.createUser();
        UserAccount left = testData.createUser();
        UUID id = newEvent(org, 3);
        join(going, id).andExpect(jsonPath("$.myStatus").value("GOING"));
        join(left, id).andExpect(jsonPath("$.myStatus").value("GOING"));
        mockMvc.perform(post("/api/events/" + id + "/leave").with(auth.bearer(left))).andExpect(status().isOk());
        join(testData.createUser(), id).andExpect(jsonPath("$.myStatus").value("GOING"));
        join(waitlisted, id).andExpect(jsonPath("$.myStatus").value("WAITLIST"));
        mockMvc.perform(post("/api/events/" + id + "/maybe").with(auth.bearer(maybe))).andExpect(status().isOk());

        startedHoursAgo(id, 4); // 3 h without a duration: celebrated an hour ago
        assertThat(attendanceJob.run(Instant.now())).isPositive();
        attendanceJob.run(Instant.now());

        awaitAsked(going, 1);
        awaitAsked(org, 1);
        assertThat(asked(maybe)).isZero();
        assertThat(asked(waitlisted)).isZero();
        assertThat(asked(left)).isZero();
        mockMvc.perform(get("/api/events/" + id).with(auth.bearer(going)))
                .andExpect(jsonPath("$.celebratedAt").isNotEmpty())
                .andExpect(jsonPath("$.attendanceOpen").value(true))
                .andExpect(jsonPath("$.attendedCount").isEmpty()) // not public
                .andExpect(jsonPath("$.myAttended").isEmpty());
        mockMvc.perform(get("/api/events/" + id).with(auth.bearer(org))).andExpect(jsonPath("$.attendedCount").value(0));
    }

    @Test
    void twoInstancesAtOnce_askOnlyOnce() throws Exception {
        UserAccount org = testData.createUser();
        UserAccount going = testData.createUser();
        UUID id = newEvent(org, null);
        join(going, id).andExpect(status().isOk());
        startedHoursAgo(id, 4);

        CyclicBarrier together = new CyclicBarrier(2);
        Runnable tick = () -> {
            try {
                together.await();
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
            attendanceJob.run(Instant.now());
        };
        CompletableFuture.allOf(CompletableFuture.runAsync(tick), CompletableFuture.runAsync(tick)).join();

        awaitAsked(going, 1);
        Thread.sleep(500);
        assertThat(asked(going)).isEqualTo(1);
    }

    @Test
    void notBeforeItIsOver_withItsDuration_norAboutOldOnes() throws Exception {
        UserAccount org = testData.createUser();
        UUID lasts90 = newEvent(org, null);
        jdbc.update("UPDATE events SET starts_at = now() - interval '1 hour', duration_min = 90, ends_at = NULL WHERE public_id = ?",
                lasts90);
        UUID old = newEvent(org, null);
        startedHoursAgo(old, 72);

        attendanceJob.run(Instant.now());
        assertThat(celebratedAt(lasts90)).isNull();
        assertThat(celebratedAt(old)).isNull();

        attendanceJob.run(Instant.now().plus(Duration.ofMinutes(31)));
        assertThat(celebratedAt(lasts90)).isNotNull();
    }

    @Test
    void aCancelledEvent_isNotAsked() throws Exception {
        UserAccount org = testData.createUser();
        UUID id = newEvent(org, null);
        mockMvc.perform(post("/api/events/" + id + "/cancel").with(auth.bearer(org))).andExpect(status().isOk());
        startedHoursAgo(id, 4);

        attendanceJob.run(Instant.now());
        assertThat(celebratedAt(id)).isNull();
    }

    @Test
    void sheAnswers_yesOrNo_onlyIfSheWasGoing() throws Exception {
        UserAccount org = testData.createUser();
        UserAccount going = testData.createUser();
        UserAccount maybe = testData.createUser();
        UserAccount stranger = testData.createUser();
        UUID id = newEvent(org, null);
        join(going, id).andExpect(status().isOk());
        mockMvc.perform(post("/api/events/" + id + "/maybe").with(auth.bearer(maybe))).andExpect(status().isOk());

        answer(going, id, true).andExpect(status().isConflict()); // not celebrated yet
        celebrate(id);

        answer(going, id, true).andExpect(status().isOk())
                .andExpect(jsonPath("$.myAttended").value(true))
                .andExpect(jsonPath("$.attendedCount").isEmpty());
        mockMvc.perform(get("/api/events/" + id).with(auth.bearer(org))).andExpect(jsonPath("$.attendedCount").value(1));
        answer(going, id, false).andExpect(status().isOk())
                .andExpect(jsonPath("$.myAttended").value(false));
        mockMvc.perform(get("/api/events/" + id).with(auth.bearer(org))).andExpect(jsonPath("$.attendedCount").value(0));
        answer(maybe, id, true).andExpect(status().isForbidden());
        answer(stranger, id, true).andExpect(status().isForbidden());
        mockMvc.perform(put("/api/events/" + id + "/attendance").with(auth.bearer(going))
                .contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isBadRequest());
    }

    @Test
    void theOrganizersMark_wins_andNobodyChangesAnythingAfter7Days() throws Exception {
        UserAccount org = testData.createUser();
        UserAccount going = testData.createUser();
        UUID id = newEvent(org, null);
        join(going, id).andExpect(status().isOk());
        celebrate(id);

        answer(going, id, true).andExpect(status().isOk());
        mark(org, id, going, false).andExpect(status().isNoContent());
        answer(going, id, true).andExpect(status().isConflict());
        mockMvc.perform(get("/api/events/" + id).with(auth.bearer(going)))
                .andExpect(jsonPath("$.myAttended").value(false));
        assertThat(jdbc.queryForObject("""
                SELECT a.attended_source FROM event_attendees a JOIN events e ON e.id = a.event_id
                WHERE e.public_id = ? AND a.user_id = ?""", String.class, id, going.getId())).isEqualTo("ORGANIZER");

        jdbc.update("UPDATE events SET celebrated_at = now() - interval '7 days 1 minute' WHERE public_id = ?", id);
        mark(org, id, going, true).andExpect(status().isConflict());
        mockMvc.perform(get("/api/events/" + id).with(auth.bearer(org)))
                .andExpect(jsonPath("$.attendanceOpen").value(false))
                .andExpect(jsonPath("$.canMarkAttendance").value(true));
    }

    @Test
    void onlyTheOrganizer_marksOthers_andOnlyPeopleInIt() throws Exception {
        UserAccount org = testData.createUser();
        UserAccount going = testData.createUser();
        UserAccount stranger = testData.createUser();
        UUID id = newEvent(org, null);
        join(going, id).andExpect(status().isOk());
        celebrate(id);

        mark(going, id, org, false).andExpect(status().isForbidden());
        mark(stranger, id, going, false).andExpect(status().isForbidden());
        mark(org, id, stranger, true).andExpect(status().isNotFound());
        mockMvc.perform(put("/api/events/" + id + "/attendees/nadie-con-este-nombre/attendance").with(auth.bearer(org))
                .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("attended", true))))
                .andExpect(status().isNotFound());
        mark(org, id, org, true).andExpect(status().isNoContent());
    }

    @Test
    void sheWhoIsNoLongerIn_afterSayingYes_isNotCounted() throws Exception {
        UserAccount org = testData.createUser();
        UserAccount going = testData.createUser();
        UUID id = newEvent(org, null);
        join(going, id).andExpect(status().isOk());
        celebrate(id);
        answer(going, id, true).andExpect(status().isOk());
        mockMvc.perform(get("/api/events/" + id).with(auth.bearer(org))).andExpect(jsonPath("$.attendedCount").value(1));

        // BUG-154: once celebrated she cannot leave it any more...
        mockMvc.perform(post("/api/events/" + id + "/leave").with(auth.bearer(going))).andExpect(status().isConflict());
        mockMvc.perform(get("/api/events/" + id).with(auth.bearer(org))).andExpect(jsonPath("$.attendedCount").value(1));
        // ...but if her place goes another way (a block cancels it whatever the state, BUG-130), she is not counted
        jdbc.update("UPDATE event_attendees SET status = 'CANCELLED' WHERE user_id = ? AND event_id = (SELECT id FROM events WHERE public_id = ?)",
                going.getId(), id);
        mockMvc.perform(get("/api/events/" + id).with(auth.bearer(org))).andExpect(jsonPath("$.attendedCount").value(0));
    }

    @Test
    void theOrganizer_marksOnlyThoseGoing_withAVisibleAccount_andNoBlock() throws Exception {
        UserAccount org = testData.createUser();
        UserAccount maybe = testData.createUser();
        UserAccount blocked = testData.createUser();
        UserAccount leaving = testData.createUser();
        UUID id = newEvent(org, null);
        mockMvc.perform(post("/api/events/" + id + "/maybe").with(auth.bearer(maybe))).andExpect(status().isOk());
        join(blocked, id).andExpect(status().isOk());
        join(leaving, id).andExpect(status().isOk());
        celebrate(id);
        jdbc.update("INSERT INTO user_blocks (blocker_id, blocked_id, created_at) VALUES (?, ?, now())", blocked.getId(), org.getId());
        jdbc.update("UPDATE users SET deletion_requested_at = now() WHERE id = ?", leaving.getId());

        mark(org, id, maybe, true).andExpect(status().isNotFound());
        mark(org, id, blocked, true).andExpect(status().isNotFound());
        mark(org, id, leaving, true).andExpect(status().isNotFound());
    }

    @Test
    void onAnEventSignedByTheCommunity_itsCaptainsMark_notAMember() throws Exception {
        UserAccount owner = testData.createUser();
        Community community = testData.createCommunity(owner);
        UserAccount member = testData.createUser();
        communityService.joinCommunity(community.getPublicId(), member);
        String response = mockMvc.perform(post("/api/events").with(auth.bearer(owner)).contentType(MediaType.APPLICATION_JSON)
                        .content(json(io.github.yagogefaell.asaltamontes.support.TestDataFactory.publishable(Map.of("title", testData.uniqueName("Firmada"), "type", "MEETUP", "timezone", "Europe/Madrid",
                                "startsAt", Instant.now().plus(3, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS).toString(),
                                "communityId", community.getPublicId(), "visibility", "PUBLIC", "hostedByCommunity", true)))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        UUID id = UUID.fromString(objectMapper.readTree(response).get("id").asText());
        join(member, id).andExpect(status().isOk());
        celebrate(id);

        mark(member, id, owner, false).andExpect(status().isForbidden());
        mark(owner, id, member, true).andExpect(status().isNoContent());
    }

    @Test
    void whoWent_isOnlyForTheOrganizer_theRestSeeTheCount() throws Exception {
        UserAccount org = testData.createUser();
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        UUID id = newEvent(org, null);
        join(ana, id).andExpect(status().isOk());
        join(bea, id).andExpect(status().isOk());
        celebrate(id);
        answer(ana, id, true).andExpect(status().isOk());
        mark(org, id, bea, false).andExpect(status().isNoContent());

        mockMvc.perform(get("/api/events/" + id + "/attendees").with(auth.bearer(org)))
                .andExpect(jsonPath("$.content[?(@.username == '" + ana.getUsername() + "')].attended").value(contains(true)))
                .andExpect(jsonPath("$.content[?(@.username == '" + bea.getUsername() + "')].attended").value(contains(false)));
        mockMvc.perform(get("/api/events/" + id + "/attendees").with(auth.bearer(ana)))
                .andExpect(jsonPath("$.content[?(@.username == '" + ana.getUsername() + "')].attended").value(contains((Object) null)))
                .andExpect(jsonPath("$.content[?(@.username == '" + bea.getUsername() + "')].attended").value(contains((Object) null)));
        mockMvc.perform(get("/api/events/" + id).with(auth.bearer(bea)))
                .andExpect(jsonPath("$.attendedCount").isEmpty())
                .andExpect(jsonPath("$.canMarkAttendance").value(false));
        mockMvc.perform(get("/api/events/" + id).with(auth.bearer(org))).andExpect(jsonPath("$.attendedCount").value(1));
    }

    @Test
    void howManyWent_isKnownByTheOrganizer_theAdministration_andTheCaptainsOfItsCommunity_only() throws Exception {
        UserAccount owner = testData.createUser();
        Community community = testData.createCommunity(owner);
        UserAccount org = testData.createUser();
        communityService.joinCommunity(community.getPublicId(), org);
        UserAccount member = testData.createUser();
        communityService.joinCommunity(community.getPublicId(), member);
        UserAccount admin = testData.createUser();
        jdbc.update("UPDATE users SET role = 'ADMIN' WHERE id = ?", admin.getId());
        UserAccount moderator = testData.createUser();
        jdbc.update("UPDATE users SET role = 'MODERATOR' WHERE id = ?", moderator.getId());
        UserAccount stranger = testData.createUser();
        String response = mockMvc.perform(post("/api/events").with(auth.bearer(org)).contentType(MediaType.APPLICATION_JSON)
                        .content(json(io.github.yagogefaell.asaltamontes.support.TestDataFactory.publishable(Map.of("title", testData.uniqueName("De la comunidad"), "type", "MEETUP", "timezone", "Europe/Madrid",
                                "startsAt", Instant.now().plus(3, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS).toString(),
                                "communityId", community.getPublicId(), "visibility", "PUBLIC")))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        UUID id = UUID.fromString(objectMapper.readTree(response).get("id").asText());
        join(member, id).andExpect(status().isOk());
        celebrate(id);
        answer(member, id, true).andExpect(status().isOk());

        for (UserAccount knows : new UserAccount[] {org, owner, admin, moderator}) {
            mockMvc.perform(get("/api/events/" + id).with(auth.bearer(knows))).andExpect(jsonPath("$.attendedCount").value(1));
        }
        for (UserAccount doesNot : new UserAccount[] {member, stranger}) {
            mockMvc.perform(get("/api/events/" + id).with(auth.bearer(doesNot))).andExpect(jsonPath("$.attendedCount").isEmpty());
        }
    }

    @Test
    void aCelebratedEvent_isFinished_soItsStartCanNoLongerMove_andTheMarksStay() throws Exception {
        // BUG-194: without an end, «¿Fuiste?» and the end of the event are both at 3 h, so a celebrated event is over
        UserAccount org = testData.createUser();
        UserAccount going = testData.createUser();
        UUID id = newEvent(org, null);
        join(going, id).andExpect(status().isOk());
        celebrate(id);
        answer(going, id, true).andExpect(status().isOk());
        mockMvc.perform(get("/api/events/" + id).with(auth.bearer(org)))
                .andExpect(jsonPath("$.status").value("FINISHED")).andExpect(jsonPath("$.inProgress").value(false));

        String tomorrow = Instant.now().plus(1, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS).toString();
        mockMvc.perform(patch("/api/events/" + id).with(auth.bearer(org)).contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("startsAt", tomorrow))))
                .andExpect(status().isConflict());
        assertThat(celebratedAt(id)).isNotNull();
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM event_attendees a JOIN events e ON e.id = a.event_id
                WHERE e.public_id = ? AND a.attended IS NOT NULL""", Integer.class, id)).isOne();
    }

    @Test
    void withoutEnd_atTwoHours_isInProgressAndNotAsked_atFour_isFinishedAndAsked() throws Exception {
        // BUG-194: the same 3 h for «En curso» and for «¿Fuiste?»
        UserAccount org = testData.createUser();
        UserAccount going = testData.createUser();
        UUID id = newEvent(org, null);
        join(going, id).andExpect(status().isOk());

        startedHoursAgo(id, 2);
        attendanceJob.run(Instant.now());
        assertThat(celebratedAt(id)).isNull();
        mockMvc.perform(get("/api/events/" + id).with(auth.bearer(going)))
                .andExpect(jsonPath("$.status").value("SCHEDULED")).andExpect(jsonPath("$.inProgress").value(true));
        // She can still leave while it is in progress
        mockMvc.perform(post("/api/events/" + id + "/leave").with(auth.bearer(going))).andExpect(status().is2xxSuccessful());

        celebrate(id);
        mockMvc.perform(get("/api/events/" + id).with(auth.bearer(org)))
                .andExpect(jsonPath("$.status").value("FINISHED")).andExpect(jsonPath("$.inProgress").value(false));
    }

    @Test
    void theSchema_keepsTheThreeColumnsTogether() throws Exception {
        UUID id = newEvent(testData.createUser(), null);
        assertThatThrownBy(() -> jdbc.update("""
                UPDATE event_attendees SET attended = true
                WHERE event_id = (SELECT id FROM events WHERE public_id = ?)""", id))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private UUID newEvent(UserAccount organizer, Integer capacity) throws Exception {
        Map<String, Object> body = new java.util.LinkedHashMap<>(Map.of("title", testData.uniqueName("Quedada"), "type", "MEETUP",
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

    private void startedHoursAgo(UUID id, int hours) {
        jdbc.update("UPDATE events SET starts_at = now() - make_interval(hours => ?), ends_at = NULL, duration_min = NULL WHERE public_id = ?",
                hours, id);
    }

    /** Over an hour ago, and the job asked about it. */
    private void celebrate(UUID id) {
        startedHoursAgo(id, 4);
        attendanceJob.run(Instant.now());
        assertThat(celebratedAt(id)).isNotNull();
    }

    private Instant celebratedAt(UUID id) {
        Timestamp at = jdbc.queryForObject("SELECT celebrated_at FROM events WHERE public_id = ?", Timestamp.class, id);
        return at == null ? null : at.toInstant();
    }

    private ResultActions join(UserAccount user, UUID id) throws Exception {
        return mockMvc.perform(post("/api/events/" + id + "/join").with(auth.bearer(user)));
    }

    private ResultActions answer(UserAccount user, UUID id, boolean attended) throws Exception {
        return mockMvc.perform(put("/api/events/" + id + "/attendance").with(auth.bearer(user))
                .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("attended", attended))));
    }

    private ResultActions mark(UserAccount user, UUID id, UserAccount who, boolean attended) throws Exception {
        return mockMvc.perform(put("/api/events/" + id + "/attendees/" + who.getUsername() + "/attendance").with(auth.bearer(user))
                .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("attended", attended))));
    }

    private int asked(UserAccount user) {
        return jdbc.queryForObject("SELECT count(*) FROM notifications WHERE recipient_id = ? AND type = 'EVENT_DID_YOU_GO'",
                Integer.class, user.getId());
    }

    private void awaitAsked(UserAccount user, int expected) {
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertThat(asked(user)).isEqualTo(expected));
    }
}
