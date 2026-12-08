package io.github.yagogefaell.asaltamontes.recommendation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;

import com.fasterxml.jackson.databind.JsonNode;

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
        UUID event = eventService.create(new CreateEventDto(testData.uniqueName("Quedada"), null, EventType.MEETUP,
                Instant.now().plus(3, ChronoUnit.DAYS), null, "Europe/Madrid", "Parking", null, null, "Vigo", null, null, null, EventVisibility.PUBLIC, null), runningMate).id();
        mockMvc.perform(post("/api/events/" + event + "/join").with(auth.bearer(me))).andExpect(status().is2xxSuccessful());
        String post = createPost(liked, null);
        mockMvc.perform(put("/api/posts/" + post + "/like").with(auth.bearer(me))).andExpect(status().isOk());

        List<String> names = usernames(me);

        // follows me 30 > one quedada together 25/3 ≈ 8.3 > one like 15/5 = 3 > nothing
        assertThat(names).contains(fan.getUsername(), runningMate.getUsername(), liked.getUsername());
        assertThat(names.indexOf(fan.getUsername())).isLessThan(names.indexOf(runningMate.getUsername()));
        assertThat(names.indexOf(runningMate.getUsername())).isLessThan(names.indexOf(liked.getUsername()));
        if (names.contains(stranger.getUsername())) {
            assertThat(names.indexOf(liked.getUsername())).isLessThan(names.indexOf(stranger.getUsername()));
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
        UUID event = eventService.create(new CreateEventDto(testData.uniqueName("Solo socias"), null, EventType.MEETUP,
                Instant.now().plus(3, ChronoUnit.DAYS), null, "Europe/Madrid", null, null, null, null, null, null, null, EventVisibility.COMMUNITY, club.getPublicId()), me).id();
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
        UUID event = eventService.create(new CreateEventDto(testData.uniqueName("Abierta"), null, EventType.MEETUP,
                Instant.now().plus(3, ChronoUnit.DAYS), null, "Europe/Madrid", null, null, null, null, null, null, null, EventVisibility.PUBLIC, club.getPublicId()), owner).id();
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

    private List<String> usernames(UserAccount user) throws Exception {
        JsonNode page = objectMapper.readTree(mockMvc.perform(get("/api/recommendations/users").param("limit", "30")
                .with(auth.bearer(user))).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        List<String> names = new ArrayList<>();
        page.get("items").forEach(item -> names.add(item.get("username").asText()));
        return names;
    }

    /** The score the recommendation query gives to {@code target}, read through the repository (null if absent). */
    @Autowired private UserRecommendationRepository repository;

    private Integer scoreOf(UserAccount viewer, UserAccount target) {
        return repository.recommend(viewer.getId(), null, 200).stream()
                .filter(s -> s.user().username().equals(target.getUsername()))
                .map(UserRecommendationRepository.Scored::score).findFirst().orElse(null);
    }
}
