package io.github.yagogefaell.asaltamontes.event.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.ResultActions;

import io.github.yagogefaell.asaltamontes.community.domain.Community;
import io.github.yagogefaell.asaltamontes.community.service.CommunityModerationService;
import io.github.yagogefaell.asaltamontes.community.service.CommunityService;
import io.github.yagogefaell.asaltamontes.event.maintenance.EventReminderJob;
import io.github.yagogefaell.asaltamontes.event.maintenance.EventSeriesJob;
import io.github.yagogefaell.asaltamontes.event.service.EventSeriesService;
import io.github.yagogefaell.asaltamontes.event.service.OpenEventsLimit;
import io.github.yagogefaell.asaltamontes.media.ImageFixtures;
import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;

/**
 * T80a (D-065): a series keeps 4 occurrences still to start (idempotent, same local time across daylight saving time),
 * joining it puts her in all of them and in the next ones, an occurrence is edited or cancelled alone, editing or
 * cancelling the series tells each person once, it counts as one open event, and the new occurrences follow the same
 * rules as one made by hand (blocks, expulsions).
 */
@SuppressWarnings("unchecked")
class EventSeriesIT extends AbstractIntegrationTest {

    private static final ZoneId MADRID = ZoneId.of("Europe/Madrid");

    @Autowired private JdbcTemplate jdbc;
    @Autowired private EventSeriesService seriesService;
    @Autowired private EventSeriesJob job;
    @Autowired private EventReminderJob reminderJob;
    @Autowired private OpenEventsLimit openEventsLimit;
    @Autowired private CommunityService communityService;
    @Autowired private CommunityModerationService moderation;

    @BeforeEach
    void limitOn() {
        ReflectionTestUtils.setField(openEventsLimit, "max", 3);
    }

    @AfterEach
    void limitOff() {
        ReflectionTestUtils.setField(openEventsLimit, "max", 1000);
    }

    @Test
    void aWeeklySeries_hasFourOccurrences_atTheSameLocalTimeAcrossDaylightSavingTime_andTheJobIsIdempotent() throws Exception {
        UserAccount ana = testData.createUser();
        // Three days before the next change of time, so the first two occurrences fall on each side of it
        Instant change = MADRID.getRules().nextTransition(Instant.now().plus(Duration.ofDays(10))).getInstant();
        ZonedDateTime start = change.atZone(MADRID).toLocalDate().minusDays(3).atTime(19, 0).atZone(MADRID);

        UUID first = id(create(ana, series(start.toInstant(), "WEEKLY"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.series.frequency").value("WEEKLY"))
                .andExpect(jsonPath("$.series.dayOfWeek").value(start.getDayOfWeek().name()))
                .andExpect(jsonPath("$.series.time").value("19:00:00"))
                .andExpect(jsonPath("$.series.member").value(false)));
        long seriesId = seriesIdOf(first);

        List<Instant> starts = starts(seriesId);
        assertThat(starts).hasSize(4);
        for (int i = 0; i < 4; i++) {
            ZonedDateTime local = starts.get(i).atZone(MADRID);
            assertThat(local.toLocalDate()).isEqualTo(start.toLocalDate().plusWeeks(i));
            assertThat(local.toLocalTime()).isEqualTo(LocalTime.of(19, 0));
        }
        assertThat(starts.get(0).atZone(MADRID).getOffset()).isNotEqualTo(starts.get(1).atZone(MADRID).getOffset());

        // Again, as often as it runs: nothing new
        job.run(Instant.now());
        job.run(Instant.now());
        assertThat(starts(seriesId)).hasSize(4);

        // Eight days later two have gone: two more, still 4 ahead, and still once
        Instant later = start.toInstant().plus(Duration.ofDays(8));
        assertThat(seriesService.maintain(seriesId, later)).isEqualTo(2);
        assertThat(seriesService.maintain(seriesId, later)).isZero();
        assertThat(starts(seriesId)).hasSize(6).filteredOn(s -> s.isAfter(later)).hasSize(4);
        assertThat(starts(seriesId).get(5).atZone(MADRID).toLocalTime()).isEqualTo(LocalTime.of(19, 0));
    }

    @Test
    void aBiweeklySeries_isEveryFourteenDays_andStopsAtItsEnd() throws Exception {
        UserAccount ana = testData.createUser();
        Instant start = Instant.now().plus(Duration.ofDays(2)).truncatedTo(ChronoUnit.MINUTES);
        Map<String, Object> body = series(start, "BIWEEKLY");
        LocalDate firstDay = start.atZone(MADRID).toLocalDate();
        ((Map<String, Object>) body.get("repeat")).put("endsOn", firstDay.plusDays(30).toString());
        long seriesId = seriesIdOf(id(create(ana, body).andExpect(status().isCreated())));

        List<Instant> starts = starts(seriesId);
        assertThat(starts).hasSize(3); // days 0, 14 and 28; 42 is after the end
        assertThat(Duration.between(starts.get(0), starts.get(1)).toDays()).isBetween(13L, 14L);
        assertThat(starts.get(1).atZone(MADRID).toLocalDate()).isEqualTo(firstDay.plusWeeks(2));
    }

    @Test
    void aSeriesIsPublished_andCountsAsOneOpenEvent() throws Exception {
        UserAccount ana = testData.createUser();
        Map<String, Object> draft = series(Instant.now().plus(Duration.ofDays(2)), "WEEKLY");
        draft.put("publish", false);
        create(ana, draft).andExpect(status().isBadRequest());

        UUID first = id(create(ana, series(Instant.now().plus(Duration.ofDays(2)), "WEEKLY")).andExpect(status().isCreated()));
        create(ana, single()).andExpect(status().isCreated());
        create(ana, single()).andExpect(status().isCreated());
        create(ana, single()).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("OPEN_EVENTS_LIMIT"));
        create(ana, series(Instant.now().plus(Duration.ofDays(3)), "WEEKLY")).andExpect(status().isConflict());

        // Its occurrences cancelled one by one, the series goes on: it still counts
        for (UUID occurrence : occurrences(seriesIdOf(first))) {
            mockMvc.perform(post("/api/events/" + occurrence + "/cancel").with(auth.bearer(ana))).andExpect(status().isOk());
        }
        create(ana, single()).andExpect(status().isConflict());
        mockMvc.perform(post("/api/events/" + first + "/series/cancel").with(auth.bearer(ana))).andExpect(status().isOk());
        create(ana, single()).andExpect(status().isCreated());
    }

    @Test
    void joiningTheSeries_putsHerInEveryOccurrence_andInTheNextOnes_leavingOneKeepsHerInTheSeries() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        UserAccount eva = testData.createUser();
        Map<String, Object> body = series(Instant.now().plus(Duration.ofDays(2)), "WEEKLY");
        body.put("capacity", 2);
        UUID first = id(create(ana, body).andExpect(status().isCreated()));
        long seriesId = seriesIdOf(first);
        List<UUID> occurrences = occurrences(seriesId);

        // Eva takes the last place of the second one: Bea waits there
        mockMvc.perform(post("/api/events/" + occurrences.get(1) + "/join").with(auth.bearer(eva))).andExpect(status().isOk());
        mockMvc.perform(post("/api/events/" + first + "/series/join").with(auth.bearer(bea)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.myStatus").value("GOING"))
                .andExpect(jsonPath("$.series.member").value(true));
        assertThat(statuses(seriesId, bea)).containsExactly("GOING", "WAITLIST", "GOING", "GOING");
        // The organizer is told once
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertThat(notifications(ana, "EVENT_JOINED")).isGreaterThanOrEqualTo(1));
        Thread.sleep(500);
        assertThat(notificationsBy(ana, "EVENT_JOINED", bea)).isEqualTo(1);
        // The organizer is already in all of them
        mockMvc.perform(post("/api/events/" + first + "/series/join").with(auth.bearer(ana))).andExpect(status().isConflict());

        // «Solo esta semana no»: out of one, still in the series
        mockMvc.perform(post("/api/events/" + occurrences.get(2) + "/leave").with(auth.bearer(bea))).andExpect(status().isOk());
        assertThat(statuses(seriesId, bea)).containsExactly("GOING", "WAITLIST", "CANCELLED", "GOING");

        // A new occurrence: she is in it without doing anything
        Instant later = startOf(occurrences.get(0)).plus(Duration.ofHours(1));
        assertThat(seriesService.maintain(seriesId, later)).isEqualTo(1);
        assertThat(statuses(seriesId, bea)).containsExactly("GOING", "WAITLIST", "CANCELLED", "GOING", "GOING");

        // Out of the series: out of every one still to start
        mockMvc.perform(post("/api/events/" + first + "/series/leave").with(auth.bearer(bea)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.series.member").value(false));
        assertThat(statuses(seriesId, bea)).containsOnly("CANCELLED");
        assertThat(seriesService.maintain(seriesId, startOf(occurrences.get(1)).plus(Duration.ofHours(1)))).isEqualTo(1);
        assertThat(statuses(seriesId, bea)).hasSize(5);
    }

    @Test
    void anOccurrenceEditedOrCancelledAlone_doesNotTouchTheOthers_andEditingTheSeriesSkipsTheEditedOne() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        Instant at19 = LocalDate.now(MADRID).plusDays(2).atTime(19, 0).atZone(MADRID).toInstant();
        UUID first = id(create(ana, series(at19, "WEEKLY")).andExpect(status().isCreated()));
        long seriesId = seriesIdOf(first);
        List<UUID> occurrences = occurrences(seriesId);
        mockMvc.perform(post("/api/events/" + first + "/series/join").with(auth.bearer(bea))).andExpect(status().isOk());

        edit(ana, "/api/events/" + occurrences.get(1), Map.of("meetingPointName", "Playa de Samil"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.series.edited").value(true));
        mockMvc.perform(post("/api/events/" + occurrences.get(2) + "/cancel").with(auth.bearer(ana))).andExpect(status().isOk());
        assertThat(column(seriesId, "meeting_point_name")).containsExactly("Alameda", "Playa de Samil", "Alameda", "Alameda");
        assertThat(column(seriesId, "status")).containsExactly("SCHEDULED", "SCHEDULED", "CANCELLED", "SCHEDULED");

        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertThat(notifications(bea, "EVENT_UPDATED")).isEqualTo(1));
        jdbc.update("DELETE FROM notifications WHERE recipient_id = ?", bea.getId());

        // The series: the ones not edited by hand, the new ones, and a new time; Bea is told once
        Map<String, Object> changes = new LinkedHashMap<>();
        changes.put("meetingPointName", "Castrelos");
        changes.put("time", "19:30");
        edit(ana, "/api/events/" + first + "/series", changes).andExpect(status().isOk())
                .andExpect(jsonPath("$.series.time").value("19:30:00"));
        assertThat(column(seriesId, "meeting_point_name")).containsExactly("Castrelos", "Playa de Samil", "Alameda", "Castrelos");
        List<Instant> starts = starts(seriesId);
        assertThat(starts.get(0).atZone(MADRID).toLocalTime()).isEqualTo(LocalTime.of(19, 30));
        assertThat(starts.get(1).atZone(MADRID).toLocalTime()).isEqualTo(LocalTime.of(19, 0));
        assertThat(starts.get(3).atZone(MADRID).toLocalTime()).isEqualTo(LocalTime.of(19, 30));
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertThat(notifications(bea, "EVENT_UPDATED")).isEqualTo(1));
        Thread.sleep(500);
        assertThat(notifications(bea, "EVENT_UPDATED")).isEqualTo(1);

        seriesService.maintain(seriesId, starts.get(0).plus(Duration.ofHours(1)));
        assertThat(column(seriesId, "meeting_point_name")).last().isEqualTo("Castrelos");
        assertThat(starts(seriesId).get(4).atZone(MADRID).toLocalTime()).isEqualTo(LocalTime.of(19, 30));

        // Its date cannot change from the series; someone else cannot edit it
        edit(ana, "/api/events/" + first + "/series", Map.of("startsAt", Instant.now().plus(Duration.ofDays(5)).toString()))
                .andExpect(status().isBadRequest());
        edit(bea, "/api/events/" + first + "/series", Map.of("title", "Mía")).andExpect(status().isForbidden());
    }

    @Test
    void theOccurrences_carryWhatToKnowAndTheHostOfTheSeries_evenWithAnOldTemplateOrTheirPhotoGone() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        UUID photo = upload(ana);
        Instant at19 = LocalDate.now(MADRID).plusDays(2).atTime(19, 0).atZone(MADRID).toInstant();
        Map<String, Object> body = series(at19, "WEEKLY");
        body.put("meetingPointPhotoMediaId", photo.toString());
        body.put("whatToBring", "Frontal");
        body.put("hasStop", true);
        body.put("stopNote", "Café al final");
        body.put("regroupPoint", "La fuente");
        UUID first = id(create(ana, body).andExpect(status().isCreated()));
        long seriesId = seriesIdOf(first);
        assertThat(column(seriesId, "what_to_bring")).hasSize(4).containsOnly("Frontal");
        assertThat(column(seriesId, "stop_note")).hasSize(4).containsOnly("Café al final");
        assertThat(column(seriesId, "regroup_point")).hasSize(4).containsOnly("La fuente");
        assertThat(column(seriesId, "meeting_point_photo_media_id")).hasSize(4).containsOnly(photo.toString());

        // The host of the series: its organizer or a member; set where she is going and in the next ones
        edit(ana, "/api/events/" + first + "/series", Map.of("host", testData.createUser().getUsername()))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/events/" + first + "/series/join").with(auth.bearer(bea))).andExpect(status().isOk());
        Map<String, Object> changes = new LinkedHashMap<>();
        changes.put("host", bea.getUsername());
        changes.put("whatToBring", "Agua");
        changes.put("hasStop", false);
        edit(ana, "/api/events/" + first + "/series", changes).andExpect(status().isOk())
                .andExpect(jsonPath("$.hostUsername").value(bea.getUsername()));
        assertThat(column(seriesId, "host_id")).hasSize(4).containsOnly(String.valueOf(bea.getId()));
        assertThat(column(seriesId, "stop_note")).hasSize(4).containsOnly((String) null);

        List<Instant> starts = starts(seriesId);
        seriesService.maintain(seriesId, starts.get(0).plus(Duration.ofHours(1)));
        assertThat(column(seriesId, "host_id")).hasSize(5).last().isEqualTo(String.valueOf(bea.getId()));
        assertThat(column(seriesId, "what_to_bring")).last().isEqualTo("Agua");
        assertThat(column(seriesId, "has_stop")).last().isIn("f", "false");
        assertThat(column(seriesId, "meeting_point_photo_media_id")).last().isEqualTo(photo.toString());

        // Its photo deleted (with its owner's account, say): the next ones come without it
        jdbc.update("DELETE FROM media WHERE id = ?", photo);
        seriesService.maintain(seriesId, starts.get(1).plus(Duration.ofHours(1)));
        assertThat(column(seriesId, "meeting_point_photo_media_id")).hasSize(6).last().isNull();
        assertThat(column(seriesId, "what_to_bring")).last().isEqualTo("Agua");

        // A template stored before T80b, without those fields
        jdbc.update("""
                UPDATE event_series SET template = template - 'meetingPointPhotoMediaId' - 'meetingPointPhotoUrl'
                    - 'whatToBring' - 'hasStop' - 'stopNote' - 'regroupPoint' - 'hostId' WHERE id = ?
                """, seriesId);
        seriesService.maintain(seriesId, starts.get(2).plus(Duration.ofHours(1)));
        assertThat(column(seriesId, "what_to_bring")).hasSize(7).last().isNull();
        assertThat(column(seriesId, "host_id")).last().isNull();

        // Leaving the series, she is no longer its host
        edit(ana, "/api/events/" + first + "/series", Map.of("host", bea.getUsername())).andExpect(status().isOk());
        assertThat(jdbc.queryForObject("SELECT template->>'hostId' FROM event_series WHERE id = ?", String.class, seriesId))
                .isEqualTo(String.valueOf(bea.getId()));
        mockMvc.perform(post("/api/events/" + first + "/series/leave").with(auth.bearer(bea))).andExpect(status().isOk());
        assertThat(jdbc.queryForObject("SELECT template->>'hostId' FROM event_series WHERE id = ?", String.class, seriesId)).isNull();
    }

    @Test
    void cancellingTheSeries_cancelsTheOnesToCome_andTellsEachPersonOnce() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        UUID first = id(create(ana, series(Instant.now().plus(Duration.ofDays(2)), "WEEKLY")).andExpect(status().isCreated()));
        long seriesId = seriesIdOf(first);
        mockMvc.perform(post("/api/events/" + first + "/series/join").with(auth.bearer(bea))).andExpect(status().isOk());

        mockMvc.perform(post("/api/events/" + first + "/series/cancel").with(auth.bearer(bea))).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/events/" + first + "/series/cancel").with(auth.bearer(ana))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"Se acaba el verano\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.series.active").value(false));
        assertThat(column(seriesId, "status")).containsOnly("CANCELLED");
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertThat(notifications(bea, "EVENT_CANCELLED")).isEqualTo(1));
        Thread.sleep(500);
        assertThat(notifications(bea, "EVENT_CANCELLED")).isEqualTo(1);

        // No more occurrences, and nobody joins it again
        assertThat(seriesService.maintain(seriesId, Instant.now().plus(Duration.ofDays(30)))).isZero();
        mockMvc.perform(post("/api/events/" + first + "/series/join").with(auth.bearer(testData.createUser())))
                .andExpect(status().isConflict());
        // Idempotent
        mockMvc.perform(post("/api/events/" + first + "/series/cancel").with(auth.bearer(ana))).andExpect(status().isOk());
    }

    @Test
    void theNewOccurrences_followTheRulesOfOneMadeByHand() throws Exception {
        UserAccount owner = testData.createUser();
        Community community = testData.createCommunity(owner);
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        UserAccount eva = testData.createUser();
        UserAccount stranger = testData.createUser();
        for (UserAccount member : List.of(ana, bea, eva)) {
            communityService.joinCommunity(community.getPublicId(), member);
        }
        Map<String, Object> body = series(Instant.now().plus(Duration.ofDays(2)), "WEEKLY");
        body.put("communityId", community.getPublicId());
        body.put("visibility", "COMMUNITY");
        UUID first = id(create(ana, body).andExpect(status().isCreated()));
        long seriesId = seriesIdOf(first);

        // Members only: a stranger cannot even see it
        mockMvc.perform(post("/api/events/" + first + "/series/join").with(auth.bearer(stranger))).andExpect(status().isNotFound());
        for (UserAccount member : List.of(bea, eva)) {
            mockMvc.perform(post("/api/events/" + first + "/series/join").with(auth.bearer(member))).andExpect(status().isOk());
        }

        // Bea blocks the organizer: out of the series and of its occurrences; Eva is expelled: the same
        mockMvc.perform(post("/api/users/{u}/block", ana.getUsername()).with(auth.bearer(bea))).andExpect(status().isNoContent());
        moderation.ban(community.getPublicId(), eva.getUsername(), "spam", owner);
        assertThat(isMember(seriesId, bea)).isFalse();
        assertThat(isMember(seriesId, eva)).isFalse();
        assertThat(statuses(seriesId, bea)).containsOnly("CANCELLED");
        assertThat(statuses(seriesId, eva)).containsOnly("CANCELLED");
        Instant later = startOf(first).plus(Duration.ofHours(1));
        assertThat(seriesService.maintain(seriesId, later)).isEqualTo(1);
        assertThat(statuses(seriesId, bea)).hasSize(4);
        assertThat(statuses(seriesId, eva)).hasSize(4);

        // The organizer leaves the community: her series ends and what is left of it is cancelled
        communityService.leaveCommunity(community.getPublicId(), ana);
        assertThat(column(seriesId, "status")).filteredOn("SCHEDULED"::equals).isEmpty();
        assertThat(seriesService.maintain(seriesId, later.plus(Duration.ofDays(7)))).isZero();
    }

    @Test
    void theDayBeforeReminder_offersThisWeekNot_toTheMembers_butNotToTheOrganizer() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        UUID first = id(create(ana, series(Instant.now().plus(Duration.ofDays(2)), "WEEKLY")).andExpect(status().isCreated()));
        mockMvc.perform(post("/api/events/" + first + "/series/join").with(auth.bearer(bea))).andExpect(status().isOk());
        jdbc.update("UPDATE events SET starts_at = ? WHERE public_id = ?",
                java.sql.Timestamp.from(Instant.now().plus(Duration.ofMinutes(23 * 60 + 30))), first);

        reminderJob.run(Instant.now());

        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
            assertThat(reminderSkip(bea, first)).containsExactly("true");
            assertThat(reminderSkip(ana, first)).hasSize(1).containsOnlyNulls();
        });
        // «Esta semana no puedo»: out of this one, still in the series
        mockMvc.perform(post("/api/events/" + first + "/leave").with(auth.bearer(bea)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.myStatus").value("CANCELLED"))
                .andExpect(jsonPath("$.series.member").value(true));
        assertThat(statuses(seriesIdOf(first), bea)).containsExactly("CANCELLED", "GOING", "GOING", "GOING");
    }

    @Test
    void threeOccurrencesInARowWithoutConfirming_askIfSheStaysOnce_andWithoutAnAnswerSheLeavesTheOnesToCome() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        UserAccount eva = testData.createUser();
        UUID first = id(create(ana, series(Instant.now().plus(Duration.ofDays(2)), "WEEKLY")).andExpect(status().isCreated()));
        long seriesId = seriesIdOf(first);
        mockMvc.perform(post("/api/events/" + first + "/series/join").with(auth.bearer(bea))).andExpect(status().isOk());
        mockMvc.perform(post("/api/events/" + first + "/series/join").with(auth.bearer(eva))).andExpect(status().isOk());
        List<UUID> occurrences = occurrences(seriesId);
        UUID next = occurrences.get(3);
        // The first three took place 3, 2 and 1 weeks ago (she joined before); nobody confirmed going
        jdbc.update("UPDATE event_series_members SET joined_at = now() - interval '60 days' WHERE series_id = ?", seriesId);
        for (int i = 0; i < 3; i++) {
            Instant start = Instant.now().minus(Duration.ofDays(7L * (3 - i)));
            jdbc.update("UPDATE events SET starts_at = ?, celebrated_at = ? WHERE public_id = ?", java.sql.Timestamp.from(start),
                    java.sql.Timestamp.from(start.plus(Duration.ofHours(2))), occurrences.get(i));
        }
        // Eva went to one of them: she is not asked
        jdbc.update("UPDATE event_attendees SET attended = true, attended_source = 'SELF', attended_at = now() "
                + "WHERE user_id = ? AND event_id = (SELECT id FROM events WHERE public_id = ?)", eva.getId(), occurrences.get(1));

        assertThat(job.stillIn(Instant.now())).isEqualTo(1);
        assertThat(job.stillIn(Instant.now())).isZero(); // asked once
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertThat(notifications(bea, "EVENT_SERIES_STILL_IN")).isEqualTo(1));
        assertThat(notifications(eva, "EVENT_SERIES_STILL_IN")).isZero();
        assertThat(jdbc.queryForObject("SELECT target_ref FROM notifications WHERE recipient_id = ? AND type = 'EVENT_SERIES_STILL_IN'",
                String.class, bea.getId())).isEqualTo(next.toString());
        mockMvc.perform(get("/api/events/" + next).with(auth.bearer(bea))).andExpect(jsonPath("$.series.stillInAsked").value(true));
        mockMvc.perform(get("/api/events/" + next).with(auth.bearer(eva))).andExpect(jsonPath("$.series.stillInAsked").value(false));

        // «Sí»: she stays, and the same three no longer count
        mockMvc.perform(post("/api/events/" + next + "/series/stay").with(auth.bearer(bea)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.series.member").value(true))
                .andExpect(jsonPath("$.series.stillInAsked").value(false));
        assertThat(job.stillIn(Instant.now())).isZero();
        // Not in the series: nothing to answer
        UserAccount noa = testData.createUser();
        mockMvc.perform(post("/api/events/" + next + "/series/stay").with(auth.bearer(noa))).andExpect(status().isConflict());

        // Asked again later and no answer in 7 days: out of the series and of the ones to come, nobody else touched
        jdbc.update("UPDATE event_series_members SET still_in_answered_at = NULL WHERE series_id = ? AND user_id = ?", seriesId, bea.getId());
        assertThat(job.stillIn(Instant.now())).isEqualTo(1);
        jdbc.update("UPDATE event_series_members SET still_in_asked_at = now() - interval '6 days' WHERE series_id = ? AND user_id = ?",
                seriesId, bea.getId());
        job.stillIn(Instant.now());
        assertThat(isMember(seriesId, bea)).isTrue();
        jdbc.update("UPDATE event_series_members SET still_in_asked_at = now() - interval '8 days' WHERE series_id = ? AND user_id = ?",
                seriesId, bea.getId());
        job.stillIn(Instant.now());
        assertThat(isMember(seriesId, bea)).isFalse();
        assertThat(statuses(seriesId, bea)).containsExactly("GOING", "GOING", "GOING", "CANCELLED");
        assertThat(isMember(seriesId, eva)).isTrue();
        assertThat(statuses(seriesId, eva)).containsOnly("GOING");
    }

    @Test
    void anEventThatDoesNotRepeat_hasNoSeries() throws Exception {
        UserAccount ana = testData.createUser();
        UUID single = id(create(ana, single()).andExpect(status().isCreated()).andExpect(jsonPath("$.series").isEmpty()));
        mockMvc.perform(post("/api/events/" + single + "/series/join").with(auth.bearer(testData.createUser())))
                .andExpect(status().isNotFound());
    }

    // ---- helpers ----

    private UUID upload(UserAccount user) throws Exception {
        String body = mockMvc.perform(multipart("/api/media")
                        .file(new MockMultipartFile("file", "a.jpg", "image/jpeg", ImageFixtures.jpeg(400, 300)))
                        .param("purpose", "EVENT_IMAGE")
                        .with(auth.bearer(user)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return UUID.fromString(objectMapper.readTree(body).get("id").asText());
    }

    private long seriesIdOf(UUID event) {
        return jdbc.queryForObject("SELECT series_id FROM events WHERE public_id = ?", Long.class, event);
    }

    private List<Instant> starts(long seriesId) {
        return jdbc.queryForList("SELECT starts_at FROM events WHERE series_id = ? ORDER BY series_index", java.sql.Timestamp.class,
                seriesId).stream().map(java.sql.Timestamp::toInstant).toList();
    }

    private List<UUID> occurrences(long seriesId) {
        return jdbc.queryForList("SELECT public_id FROM events WHERE series_id = ? ORDER BY series_index", UUID.class, seriesId);
    }

    private List<String> column(long seriesId, String column) {
        return jdbc.queryForList("SELECT " + column + " FROM events WHERE series_id = ? ORDER BY series_index", String.class, seriesId);
    }

    private Instant startOf(UUID event) {
        return jdbc.queryForObject("SELECT starts_at FROM events WHERE public_id = ?", java.sql.Timestamp.class, event).toInstant();
    }

    /** Her status in each occurrence, in order; an occurrence she was never in is left out. */
    private List<String> statuses(long seriesId, UserAccount user) {
        return jdbc.queryForList("""
                SELECT a.status FROM events e JOIN event_attendees a ON a.event_id = e.id AND a.user_id = ?
                WHERE e.series_id = ? ORDER BY e.series_index
                """, String.class, user.getId(), seriesId);
    }

    private boolean isMember(long seriesId, UserAccount user) {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM event_series_members WHERE series_id = ? AND user_id = ?)", Boolean.class,
                seriesId, user.getId()));
    }

    private int notifications(UserAccount user, String type) {
        return jdbc.queryForObject("SELECT count(*) FROM notifications WHERE recipient_id = ? AND type = ?", Integer.class,
                user.getId(), type);
    }

    /** The «skipWeek» of each reminder she got for this event (null when it has none). */
    private List<String> reminderSkip(UserAccount user, UUID event) {
        return jdbc.queryForList("""
                SELECT payload->>'skipWeek' FROM notifications WHERE recipient_id = ? AND type = 'EVENT_REMINDER' AND target_ref = ?
                """, String.class, user.getId(), event.toString());
    }

    private int notificationsBy(UserAccount user, String type, UserAccount actor) {
        return jdbc.queryForObject("SELECT count(*) FROM notifications WHERE recipient_id = ? AND type = ? AND actor_id = ?",
                Integer.class, user.getId(), type, actor.getId());
    }

    private ResultActions create(UserAccount user, Map<String, Object> body) throws Exception {
        return mockMvc.perform(post("/api/events").with(auth.bearer(user)).contentType(MediaType.APPLICATION_JSON).content(json(io.github.yagogefaell.asaltamontes.support.TestDataFactory.publishable(body))));
    }

    private ResultActions edit(UserAccount user, String url, Map<String, Object> body) throws Exception {
        return mockMvc.perform(patch(url).with(auth.bearer(user)).contentType(MediaType.APPLICATION_JSON).content(json(body)));
    }

    private UUID id(ResultActions created) throws Exception {
        return UUID.fromString(objectMapper.readTree(created.andReturn().getResponse().getContentAsString()).get("id").asText());
    }

    private Map<String, Object> series(Instant startsAt, String frequency) {
        Map<String, Object> body = single();
        body.put("startsAt", startsAt.truncatedTo(ChronoUnit.MINUTES).toString());
        Map<String, Object> repeat = new LinkedHashMap<>();
        repeat.put("frequency", frequency);
        body.put("repeat", repeat);
        return body;
    }

    private Map<String, Object> single() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("title", testData.uniqueName("Martes"));
        body.put("type", "MEETUP");
        body.put("timezone", "Europe/Madrid");
        body.put("startsAt", Instant.now().plus(Duration.ofDays(3)).truncatedTo(ChronoUnit.SECONDS).toString());
        body.put("meetingPointName", "Alameda");
        body.put("latitude", 42.23);
        body.put("longitude", -8.72);
        body.put("distanceKm", 8);
        body.put("durationMin", 90);
        body.put("level", "ALL");
        body.put("terrain", "MIXED");
        body.put("publish", true);
        return body;
    }
}
