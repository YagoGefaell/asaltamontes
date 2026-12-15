package io.github.yagogefaell.asaltamontes.recommendation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;


import io.github.yagogefaell.asaltamontes.community.domain.Community;
import io.github.yagogefaell.asaltamontes.community.service.CommunityService;
import io.github.yagogefaell.asaltamontes.event.domain.EventType;
import io.github.yagogefaell.asaltamontes.event.domain.EventVisibility;
import io.github.yagogefaell.asaltamontes.event.dto.CreateEventDto;
import io.github.yagogefaell.asaltamontes.event.service.EventService;
import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;

/**
 * T32f: what she does weighs in the people recommended to her: who follows her and she does not follow back, who goes
 * to her same quedadas and whose profile posts she likes or comments. A community post never brings its author (D-032).
 */
class UserRecommendationBehaviourIT extends AbstractIntegrationTest {

    @Autowired private JdbcTemplate jdbc;
    @Autowired private EventService eventService;
    @Autowired private CommunityService communityService;

    @Test
    void whoFollowsHer_goesWithHer_orWhosePostsSheLikes_comeBeforeAStranger() throws Exception {
        UserAccount me = testData.createUser();
        UserAccount fan = testData.createUser();
        UserAccount runningMate = testData.createUser();
        UserAccount liked = testData.createUser();
        UserAccount stranger = testData.createUser();
        jdbc.update("UPDATE user_profiles SET followers_count = 0 WHERE user_id IN (?, ?, ?, ?)",
                fan.getId(), runningMate.getId(), liked.getId(), stranger.getId());

        follow(fan, me);
        UUID event = eventService.create(io.github.yagogefaell.asaltamontes.support.TestDataFactory.publishable(new CreateEventDto(testData.uniqueName("Quedada"), null, EventType.MEETUP,
                Instant.now().plus(3, ChronoUnit.DAYS), null, "Europe/Madrid", "Parking", null, null, "Vigo", null, null, null, EventVisibility.PUBLIC, null)), runningMate).id();
        mockMvc.perform(post("/api/events/" + event + "/join").with(auth.bearer(me))).andExpect(status().is2xxSuccessful());
        String post = createPost(liked, null);
        mockMvc.perform(put("/api/posts/" + post + "/like").with(auth.bearer(me))).andExpect(status().isOk());

        // Compared by score, not by position in a short page: the shared test database fills the top with other users
        Map<String, Integer> scores = scoresOf(me);
        Integer fanScore = scores.get(fan.getUsername());
        Integer mateScore = scores.get(runningMate.getUsername());
        Integer likedScore = scores.get(liked.getUsername());

        // follows me 30 > one quedada together 25/3 ≈ 8.3 > one like 15/5 = 3 > nothing
        assertThat(fanScore).isNotNull();
        assertThat(mateScore).isNotNull().isLessThan(fanScore);
        assertThat(likedScore).isNotNull().isLessThan(mateScore);
        Integer strangerScore = scores.get(stranger.getUsername());
        if (strangerScore != null) {
            assertThat(strangerScore).isLessThan(likedScore);
        }
    }

    @Test
    void likingACommunityPost_neverRecommendsItsAuthor() throws Exception {
        UserAccount me = testData.createUser();
        UserAccount owner = testData.createUser();
        UserAccount writer = testData.createUser();
        jdbc.update("UPDATE user_profiles SET followers_count = 0, city = NULL WHERE user_id IN (?, ?)", owner.getId(), writer.getId());
        jdbc.update("UPDATE user_profiles SET city = NULL WHERE user_id = ?", me.getId());
        Community club = testData.createCommunity(owner);
        communityService.joinCommunity(club.getPublicId(), writer);
        mockMvc.perform(put("/api/communities/" + club.getPublicId() + "/members/" + writer.getUsername() + "/role")
                .with(auth.bearer(owner)).contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"MODERATOR\"}"))
                .andExpect(status().isNoContent());
        // She is not a member, so no shared community either: the only link would be the like
        String post = createPost(writer, club.getSlug());
        communityService.joinCommunity(club.getPublicId(), me);
        mockMvc.perform(put("/api/posts/" + post + "/like").with(auth.bearer(me))).andExpect(status().isOk());
        mockMvc.perform(post("/api/communities/" + club.getPublicId() + "/leave").with(auth.bearer(me))).andExpect(status().is2xxSuccessful());

        Integer score = scoreOf(me, writer);
        // Either not recommended at all, or only by the signals that are not the like (the "top" candidates)
        assertThat(score == null || score < 300).as("score %s", score).isTrue();
    }

    @Test
    void aQuedadaSheCanNoLongerSee_bringsNobody() throws Exception {
        UserAccount me = testData.createUser();
        UserAccount owner = testData.createUser();
        UserAccount bea = testData.createUser();
        jdbc.update("UPDATE user_profiles SET followers_count = 0, city = NULL WHERE user_id IN (?, ?, ?)", me.getId(), owner.getId(), bea.getId());
        Community club = testData.createCommunity(owner);
        communityService.joinCommunity(club.getPublicId(), me);
        communityService.joinCommunity(club.getPublicId(), bea);
        mockMvc.perform(put("/api/communities/" + club.getPublicId() + "/members/" + me.getUsername() + "/role")
                .with(auth.bearer(owner)).contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"MODERATOR\"}"))
                .andExpect(status().isNoContent());
        // A members-only quedada she organizes; then she leaves the club (she stays as organizer and GOING)
        UUID event = eventService.create(io.github.yagogefaell.asaltamontes.support.TestDataFactory.publishable(new CreateEventDto(testData.uniqueName("Solo socias"), null, EventType.MEETUP,
                Instant.now().plus(3, ChronoUnit.DAYS), null, "Europe/Madrid", null, null, null, null, null, null, null, EventVisibility.COMMUNITY, club.getPublicId())), me).id();
        mockMvc.perform(post("/api/events/" + event + "/join").with(auth.bearer(bea))).andExpect(status().is2xxSuccessful());
        mockMvc.perform(post("/api/communities/" + club.getPublicId() + "/leave").with(auth.bearer(me))).andExpect(status().is2xxSuccessful());

        Integer score = scoreOf(me, bea);
        // Not the 25/3 ≈ 8.3 points of a quedada together: she cannot see who goes to it any more
        assertThat(score == null || score < 800).as("score %s", score).isTrue();
    }

    @Test
    void aPublicQuedadaOfACommunityThatExpelledHer_bringsNobody() throws Exception {
        UserAccount me = testData.createUser();
        UserAccount owner = testData.createUser();
        UserAccount bea = testData.createUser();
        jdbc.update("UPDATE user_profiles SET followers_count = 0, city = NULL WHERE user_id IN (?, ?, ?)", me.getId(), owner.getId(), bea.getId());
        Community club = testData.createCommunity(owner);
        communityService.joinCommunity(club.getPublicId(), me);
        UUID event = eventService.create(io.github.yagogefaell.asaltamontes.support.TestDataFactory.publishable(new CreateEventDto(testData.uniqueName("Abierta"), null, EventType.MEETUP,
                Instant.now().plus(3, ChronoUnit.DAYS), null, "Europe/Madrid", null, null, null, null, null, null, null, EventVisibility.PUBLIC, club.getPublicId())), owner).id();
        mockMvc.perform(post("/api/events/" + event + "/join").with(auth.bearer(me))).andExpect(status().is2xxSuccessful());
        mockMvc.perform(post("/api/events/" + event + "/join").with(auth.bearer(bea))).andExpect(status().is2xxSuccessful());
        // Already held: her attendance stays after the expulsion
        jdbc.update("UPDATE events SET starts_at = now() - interval '2 days' WHERE public_id = ?", event);
        mockMvc.perform(post("/api/communities/" + club.getPublicId() + "/members/" + me.getUsername() + "/ban")
                .with(auth.bearer(owner)).contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"Spam\"}"))
                .andExpect(status().isNoContent());

        Integer score = scoreOf(me, bea);
        // BUG-160 (D-078): expelled, she sees none of its quedadas, so it tells her nobody
        assertThat(score == null || score < 800).as("score %s", score).isTrue();
    }

    // ---------------------------------------------------------------- helpers

    private String createPost(UserAccount author, String communitySlug) throws Exception {
        Map<String, Object> body = new java.util.HashMap<>();
        body.put("communitySlug", communitySlug);
        body.put("body", "hola");
        return objectMapper.readTree(mockMvc.perform(post("/api/posts").with(auth.bearer(author))
                        .contentType(MediaType.APPLICATION_JSON).content(json(body)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asText();
    }

    private void follow(UserAccount follower, UserAccount followed) throws Exception {
        mockMvc.perform(post("/api/users/follow/" + followed.getUsername()).with(auth.bearer(follower)))
                .andExpect(status().is2xxSuccessful());
    }

    /** The score the recommendation query gives to {@code target}, read through the repository (null if absent). */
    @Autowired private UserRecommendationRepository repository;

    private Integer scoreOf(UserAccount viewer, UserAccount target) {
        return scoresOf(viewer).get(target.getUsername());
    }

    private Map<String, Integer> scoresOf(UserAccount viewer) {
        Map<String, Integer> scores = new HashMap<>();
        repository.recommend(viewer.getId(), null, 200).forEach(s -> scores.put(s.user().username(), s.score()));
        return scores;
    }
}
