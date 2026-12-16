package io.github.yagogefaell.asaltamontes.event.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;

import io.github.yagogefaell.asaltamontes.community.domain.Community;
import io.github.yagogefaell.asaltamontes.media.ImageFixtures;
import io.github.yagogefaell.asaltamontes.media.service.MediaUrlSigner;
import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.support.TestDataFactory;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;

/** T89a (P5): photos of an event and its «Recuerdo» card, only for those who went. */
class EventPhotoIT extends AbstractIntegrationTest {

    @Autowired private JdbcTemplate jdbc;
    @Autowired private MediaUrlSigner signer;

    @Test
    void sheWent_uploadsAPhoto_andWhoWentSeeItSigned_withoutNames() throws Exception {
        UserAccount org = testData.createUser();
        UserAccount ana = testData.createUser();
        UserAccount eva = testData.createUser();
        UUID id = newEvent(org, Map.of());
        join(ana, id);
        join(eva, id);
        went(id, ana, eva);

        UUID photo = addOk(ana, id);

        mockMvc.perform(get("/api/events/" + id + "/photos").with(auth.bearer(eva)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].id").value(photo.toString()))
                .andExpect(jsonPath("$.content[0].mine").value(false))
                .andExpect(jsonPath("$.content[0].urls.medium").value(containsString("/media/event-photo/" + photo + "/medium.jpg?e=")))
                .andExpect(jsonPath("$.content[0].uploader").doesNotExist())
                .andExpect(jsonPath("$.content[0].author").doesNotExist());
        mockMvc.perform(get("/api/events/" + id + "/photos").with(auth.bearer(ana)))
                .andExpect(jsonPath("$.content[0].mine").value(true));

        // Served only signed: the folder is private like the one of post photos
        assertThat(MediaUrlSigner.isSignedKey("event-photo/" + photo + "/medium.jpg")).isTrue();
        assertThat(signer.verify("/media/event-photo/" + photo + "/medium.jpg")).isFalse();
    }

    @Test
    void onlyWhoConfirmedSheWent_uploadsSeesAndGetsTheCard() throws Exception {
        UserAccount org = testData.createUser();
        UserAccount ana = testData.createUser();
        UserAccount said = testData.createUser();
        UserAccount stranger = testData.createUser();
        UUID id = newEvent(org, Map.of());
        join(ana, id);
        join(said, id);
        went(id, ana);
        jdbc.update("UPDATE event_attendees SET attended = false, attended_source = 'SELF', attended_at = now()"
                + " WHERE user_id = ? AND event_id = (SELECT id FROM events WHERE public_id = ?)", said.getId(), id);

        for (UserAccount who : new UserAccount[] {said, stranger, org}) { // going without confirming is not having gone
            UUID media = upload(who, "EVENT_PHOTO");
            add(who, id, media).andExpect(status().isForbidden());
            mockMvc.perform(get("/api/events/" + id + "/photos").with(auth.bearer(who))).andExpect(status().isForbidden());
            mockMvc.perform(get("/api/events/" + id + "/memory").with(auth.bearer(who))).andExpect(status().isForbidden());
        }
        mockMvc.perform(get("/api/events/" + id + "/memory").with(auth.bearer(ana))).andExpect(status().isOk());
        mockMvc.perform(get("/api/events/" + UUID.randomUUID() + "/photos").with(auth.bearer(ana))).andExpect(status().isNotFound());
    }

    @Test
    void onlyHerOwnUploads_forEventPhotos_upToTen() throws Exception {
        UserAccount org = testData.createUser();
        UserAccount ana = testData.createUser();
        UserAccount eva = testData.createUser();
        UUID id = newEvent(org, Map.of());
        join(ana, id);
        join(eva, id);
        went(id, ana, eva);

        add(ana, id, upload(eva, "EVENT_PHOTO")).andExpect(status().isNotFound()); // somebody else's
        add(ana, id, upload(ana, "POST_IMAGE")).andExpect(status().isBadRequest()); // other purpose
        UUID first = addOk(ana, id);
        add(eva, id, first).andExpect(status().isNotFound());
        add(ana, id, first).andExpect(status().isConflict()); // already in

        for (int i = 1; i < 10; i++) {
            addOk(ana, id);
        }
        add(ana, id, upload(ana, "EVENT_PHOTO")).andExpect(status().isConflict());
        addOk(eva, id); // the limit is per person
    }

    @Test
    void sheDeletesHers_theOrganizerAnyOne_nobodyElse() throws Exception {
        UserAccount org = testData.createUser();
        UserAccount ana = testData.createUser();
        UserAccount eva = testData.createUser();
        UUID id = newEvent(org, Map.of());
        join(ana, id);
        join(eva, id);
        went(id, ana, eva);
        UUID mine = addOk(ana, id);
        UUID other = addOk(ana, id);

        remove(eva, id, mine).andExpect(status().isNotFound());
        remove(ana, id, mine).andExpect(status().isNoContent());
        remove(ana, id, mine).andExpect(status().isNotFound());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM media WHERE id = ?", Integer.class, mine)).isZero();

        remove(org, id, other).andExpect(status().isNoContent()); // moderation by the organizer
        mockMvc.perform(get("/api/events/" + id + "/photos").with(auth.bearer(eva)))
                .andExpect(jsonPath("$.content.length()").value(0));
    }

    @Test
    void theCard_namesNobody_andPointsToTheNextPublicEventOfTheCommunity() throws Exception {
        UserAccount org = testData.createUser();
        UserAccount ana = testData.createUser();
        Community community = testData.createCommunity(org);
        Map<String, Object> inCommunity = Map.of("communityId", community.getPublicId(), "visibility", "PUBLIC",
                "meetingPointName", "Fuente de la Plaza", "city", "Vigo");
        UUID id = newEvent(org, inCommunity);
        join(ana, id);
        went(id, ana);
        startedDaysAgo(id, 1);
        UUID membersOnly = newEvent(org, Map.of("communityId", community.getPublicId(), "visibility", "COMMUNITY"));
        startsInDays(membersOnly, 2);
        UUID next = newEvent(org, inCommunity);
        startsInDays(next, 5);
        UUID later = newEvent(org, inCommunity);
        startsInDays(later, 9);

        mockMvc.perform(get("/api/events/" + id + "/memory").with(auth.bearer(ana)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.place").value("Fuente de la Plaza"))
                .andExpect(jsonPath("$.communityName").value(community.getName()))
                .andExpect(jsonPath("$.attendeeCount").value(2))
                .andExpect(jsonPath("$.next.id").value(next.toString()))
                .andExpect(jsonPath("$.title").doesNotExist())
                .andExpect(jsonPath("$.organizer").doesNotExist())
                .andExpect(jsonPath("$.attendees").doesNotExist());
        jdbc.update("UPDATE communities SET visibility = 'PRIVATE' WHERE id = ?", community.getId());
        mockMvc.perform(get("/api/events/" + id + "/memory").with(auth.bearer(ana)))
                .andExpect(jsonPath("$.communityName").isEmpty()); // a private community is not named

        // Not public: only the city; and nothing next when no public one is coming
        UUID personal = newEvent(org, Map.of("meetingPointName", "Portal de mi casa", "city", "Vigo"));
        join(ana, personal);
        // Whoever is already in it keeps seeing it (T94)
        jdbc.update("UPDATE events SET visibility = 'FOLLOWERS' WHERE public_id = ?", personal);
        went(personal, ana);
        mockMvc.perform(get("/api/events/" + personal + "/memory").with(auth.bearer(ana)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.place").value(not("Portal de mi casa")))
                .andExpect(jsonPath("$.next").isEmpty());
    }

    // ----- helpers -----

    private UUID newEvent(UserAccount organizer, Map<String, Object> extra) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>(Map.of("title", testData.uniqueName("Quedada"), "type", "MEETUP",
                "timezone", "Europe/Madrid",
                "startsAt", Instant.now().plus(3, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS).toString()));
        body.putAll(extra);
        String response = mockMvc.perform(post("/api/events").with(auth.bearer(organizer))
                        .contentType(MediaType.APPLICATION_JSON).content(json(TestDataFactory.publishable(body))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return UUID.fromString(objectMapper.readTree(response).get("id").asText());
    }

    private void join(UserAccount user, UUID id) throws Exception {
        mockMvc.perform(post("/api/events/" + id + "/join").with(auth.bearer(user))).andExpect(status().isOk())
                .andExpect(jsonPath("$.myStatus").value("GOING"));
    }

    /** The «Sí» of «¿Fuiste?» (T79), written directly: the window and the job are tested elsewhere. */
    private void went(UUID id, UserAccount... users) {
        for (UserAccount user : users) {
            jdbc.update("UPDATE event_attendees SET attended = true, attended_source = 'SELF', attended_at = now()"
                    + " WHERE user_id = ? AND event_id = (SELECT id FROM events WHERE public_id = ?)", user.getId(), id);
        }
    }

    private void startedDaysAgo(UUID id, int days) {
        jdbc.update("UPDATE events SET starts_at = now() - make_interval(days => ?), ends_at = NULL, duration_min = NULL"
                + " WHERE public_id = ?", days, id);
    }

    private void startsInDays(UUID id, int days) {
        jdbc.update("UPDATE events SET starts_at = now() + make_interval(days => ?), ends_at = NULL WHERE public_id = ?", days, id);
    }

    private UUID upload(UserAccount user, String purpose) throws Exception {
        String response = mockMvc.perform(multipart("/api/media")
                        .file(new MockMultipartFile("file", "foto.jpg", "image/jpeg", ImageFixtures.jpeg(200, 150)))
                        .param("purpose", purpose).with(auth.bearer(user)).accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return UUID.fromString(objectMapper.readTree(response).get("id").asText());
    }

    private ResultActions add(UserAccount user, UUID id, UUID mediaId) throws Exception {
        return mockMvc.perform(post("/api/events/" + id + "/photos").with(auth.bearer(user))
                .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("mediaId", mediaId))));
    }

    private UUID addOk(UserAccount user, UUID id) throws Exception {
        String response = add(user, id, upload(user, "EVENT_PHOTO")).andExpect(status().isCreated())
                .andExpect(jsonPath("$.mine").value(true)).andReturn().getResponse().getContentAsString();
        return UUID.fromString(objectMapper.readTree(response).get("id").asText());
    }

    private ResultActions remove(UserAccount user, UUID id, UUID photo) throws Exception {
        return mockMvc.perform(delete("/api/events/" + id + "/photos/" + photo).with(auth.bearer(user)));
    }
}
