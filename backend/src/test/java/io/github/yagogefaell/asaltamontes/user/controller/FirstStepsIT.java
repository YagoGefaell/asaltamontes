package io.github.yagogefaell.asaltamontes.user.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;

import io.github.yagogefaell.asaltamontes.community.domain.Community;
import io.github.yagogefaell.asaltamontes.community.service.CommunityModerationService;
import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;

/** T86a (D-069): «Primeros pasos» on Home, for new users, marked by what she does and closed for good on the server. */
class FirstStepsIT extends AbstractIntegrationTest {

    @Autowired private JdbcTemplate jdbc;
    @Autowired private CommunityModerationService moderationService;

    @Test
    void aNewAccount_seesTheCard_withNoStepDone() throws Exception {
        UserAccount ana = testData.createUser();

        firstSteps(ana)
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.visible").value(true))
                .andExpect(jsonPath("$.photo").value(false))
                .andExpect(jsonPath("$.bio").value(false))
                .andExpect(jsonPath("$.zone").value(false))
                .andExpect(jsonPath("$.community").value(false))
                .andExpect(jsonPath("$.event").value(false));
    }

    @Test
    void eachStep_isMarkedByWhatSheDoes_andTheCompleteCardStaysUntilClosed() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount org = testData.createUser();

        jdbc.update("UPDATE user_profiles SET city = 'Vigo', home_lat = 42.24, home_lng = -8.72 WHERE user_id = ?", ana.getId());
        firstSteps(ana).andExpect(jsonPath("$.zone").value(true)).andExpect(jsonPath("$.visible").value(true));

        Community community = testData.createCommunity(org);
        mockMvc.perform(post("/api/communities/" + community.getPublicId() + "/join").with(auth.bearer(ana)))
                .andExpect(status().is2xxSuccessful());
        firstSteps(ana).andExpect(jsonPath("$.community").value(true)).andExpect(jsonPath("$.visible").value(true));

        UUID event = createEvent(org);
        mockMvc.perform(post("/api/events/" + event + "/join").with(auth.bearer(ana))).andExpect(status().isOk());
        firstSteps(ana).andExpect(jsonPath("$.event").value(true)).andExpect(jsonPath("$.visible").value(true));

        jdbc.update("UPDATE user_profiles SET profile_picture_url = 'https://lh3.googleusercontent.com/a/ana' WHERE user_id = ?",
                ana.getId());
        firstSteps(ana).andExpect(jsonPath("$.photo").value(true)).andExpect(jsonPath("$.visible").value(true));

        jdbc.update("UPDATE user_profiles SET bio = 'Corro por el monte los domingos' WHERE user_id = ?", ana.getId());
        // All 5 done: still visible, so she sees it complete once; the client then closes it (T101)
        firstSteps(ana)
                .andExpect(jsonPath("$.bio").value(true))
                .andExpect(jsonPath("$.visible").value(true));
        mockMvc.perform(delete("/api/users/me/first-steps").with(auth.bearer(ana))).andExpect(status().isNoContent());
        firstSteps(ana).andExpect(jsonPath("$.visible").value(false));
    }

    @Test
    void theProfileSteps_countUploadedOrGooglePhotos_andNoBlankText() throws Exception {
        UserAccount ana = testData.createUser();

        jdbc.update("UPDATE user_profiles SET profile_picture_url = '  ', bio = '  ' WHERE user_id = ?", ana.getId());
        firstSteps(ana).andExpect(jsonPath("$.photo").value(false)).andExpect(jsonPath("$.bio").value(false));

        jdbc.update("UPDATE user_profiles SET profile_picture_url = '', bio = '' WHERE user_id = ?", ana.getId());
        firstSteps(ana).andExpect(jsonPath("$.photo").value(false)).andExpect(jsonPath("$.bio").value(false));

        UUID avatar = UUID.randomUUID();
        jdbc.update("INSERT INTO media (id, owner_id, purpose, status, width, height, bytes, created_at)"
                + " VALUES (?, ?, 'AVATAR', 'READY', 100, 100, 10, now())", avatar, ana.getId());
        jdbc.update("UPDATE user_profiles SET avatar_media_id = ?, profile_picture_url = NULL, bio = ' Hola ' WHERE user_id = ?",
                avatar, ana.getId());
        firstSteps(ana).andExpect(jsonPath("$.photo").value(true)).andExpect(jsonPath("$.bio").value(true));
    }

    @Test
    void withTheThreeActivityStepsButNoPhoto_aNewAccountStillSeesIt_andAnOldOneDoesNot() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount org = testData.createUser();
        jdbc.update("UPDATE user_profiles SET city = 'Vigo', home_lat = 42.24, home_lng = -8.72 WHERE user_id = ?", ana.getId());
        Community community = testData.createCommunity(org);
        mockMvc.perform(post("/api/communities/" + community.getPublicId() + "/join").with(auth.bearer(ana)))
                .andExpect(status().is2xxSuccessful());
        UUID event = createEvent(org);
        mockMvc.perform(post("/api/events/" + event + "/join").with(auth.bearer(ana))).andExpect(status().isOk());

        firstSteps(ana).andExpect(jsonPath("$.photo").value(false)).andExpect(jsonPath("$.visible").value(true));

        jdbc.update("UPDATE users SET created_at = now() - interval '45 days' WHERE id = ?", ana.getId());
        firstSteps(ana).andExpect(jsonPath("$.visible").value(false));
    }

    @Test
    void closingIt_isRemembered_andClosingAgainIsNotAnError() throws Exception {
        UserAccount ana = testData.createUser();

        mockMvc.perform(delete("/api/users/me/first-steps").with(auth.bearer(ana))).andExpect(status().isNoContent());
        firstSteps(ana).andExpect(jsonPath("$.visible").value(false));
        Object closedAt = jdbc.queryForObject("SELECT first_steps_dismissed_at FROM user_profiles WHERE user_id = ?",
                Object.class, ana.getId());
        assertThat(closedAt).isNotNull();

        mockMvc.perform(delete("/api/users/me/first-steps").with(auth.bearer(ana))).andExpect(status().isNoContent());
        assertThat(jdbc.queryForObject("SELECT first_steps_dismissed_at FROM user_profiles WHERE user_id = ?",
                Object.class, ana.getId())).isEqualTo(closedAt);
    }

    @Test
    void anOldAccount_seesItOnlyWhileSheHasNeverSignedUpToAnEvent() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount org = testData.createUser();
        jdbc.update("UPDATE users SET created_at = now() - interval '45 days' WHERE id = ?", ana.getId());

        firstSteps(ana).andExpect(jsonPath("$.visible").value(true));

        UUID event = createEvent(org);
        mockMvc.perform(post("/api/events/" + event + "/join").with(auth.bearer(ana))).andExpect(status().isOk());
        firstSteps(ana).andExpect(jsonPath("$.event").value(true)).andExpect(jsonPath("$.visible").value(false));
    }

    @Test
    void leavingTheEvent_orBeingBannedFromTheCommunity_undoesTheStep() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount org = testData.createUser();
        Community community = testData.createCommunity(org);
        mockMvc.perform(post("/api/communities/" + community.getPublicId() + "/join").with(auth.bearer(ana)))
                .andExpect(status().is2xxSuccessful());
        UUID event = createEvent(org);
        mockMvc.perform(post("/api/events/" + event + "/join").with(auth.bearer(ana))).andExpect(status().isOk());

        mockMvc.perform(post("/api/events/" + event + "/leave").with(auth.bearer(ana))).andExpect(status().is2xxSuccessful());
        moderationService.ban(community.getPublicId(), ana.getUsername(), "spam", org);

        firstSteps(ana).andExpect(jsonPath("$.community").value(false)).andExpect(jsonPath("$.event").value(false));
    }

    @Test
    void withoutASession_itIsUnauthorized() throws Exception {
        mockMvc.perform(get("/api/users/me/first-steps")).andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/users/me/first-steps")).andExpect(status().isUnauthorized());
    }

    private ResultActions firstSteps(UserAccount user) throws Exception {
        return mockMvc.perform(get("/api/users/me/first-steps").with(auth.bearer(user)));
    }

    private UUID createEvent(UserAccount organiser) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("title", "Rodaje suave");
        body.put("type", "MEETUP");
        body.put("timezone", "Europe/Madrid");
        body.put("startsAt", Instant.now().plus(Duration.ofDays(3)).truncatedTo(ChronoUnit.SECONDS).toString());
        body.put("meetingPointName", "Playa");
        body.put("latitude", 42.24);
        body.put("longitude", -8.72);
        body.put("distanceKm", 8);
        body.put("level", "ALL");
        body.put("terrain", "MIXED");
        body.put("publish", true);
        String response = mockMvc.perform(post("/api/events").with(auth.bearer(organiser))
                        .contentType(MediaType.APPLICATION_JSON).content(json(io.github.yagogefaell.asaltamontes.support.TestDataFactory.publishable(body))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return UUID.fromString(objectMapper.readTree(response).get("id").asText());
    }
}
