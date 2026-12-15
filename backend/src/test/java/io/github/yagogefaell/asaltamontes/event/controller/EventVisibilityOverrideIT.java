package io.github.yagogefaell.asaltamontes.event.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
import io.github.yagogefaell.asaltamontes.community.domain.CommunityRole;
import io.github.yagogefaell.asaltamontes.community.service.CommunityModerationService;
import io.github.yagogefaell.asaltamontes.community.service.CommunityService;
import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;

/**
 * T95 (D-076): a visibility chosen on purpose for one event (wider or narrower than the setting) is kept when the setting
 * of its community or of its organizer changes; going back to the setting makes it follow again.
 */
class EventVisibilityOverrideIT extends AbstractIntegrationTest {

    @Autowired private CommunityService communityService;
    @Autowired private CommunityModerationService moderation;
    @Autowired private JdbcTemplate jdbc;

    @Test
    void sheMakesOneEventPublic_andChangingHerSetting_doesNotTouchIt() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount stranger = testData.createUser();
        mine(ana, Map.of("eventVisibility", "FRIENDS")).andExpect(status().isOk());

        UUID open = create(ana, event(Map.of("visibility", "PUBLIC", "customVisibility", true)));
        UUID following = create(ana, event(Map.of()));
        assertThat(visibilityOf(open)).isEqualTo("PUBLIC");
        assertThat(visibilityOf(following)).isEqualTo("FRIENDS");
        // Only she knows it was chosen: it would hint at her private setting
        mockMvc.perform(get("/api/events/" + open).with(auth.bearer(stranger))).andExpect(status().isOk())
                .andExpect(jsonPath("$.customVisibility").value(false))
                .andExpect(jsonPath("$.visibilityChoices").isEmpty());
        mockMvc.perform(get("/api/events/" + open).with(auth.bearer(ana)))
                .andExpect(jsonPath("$.customVisibility").value(true))
                .andExpect(jsonPath("$.visibilityChoices").value(org.hamcrest.Matchers.contains("PUBLIC", "FOLLOWERS", "FRIENDS")));

        mine(ana, Map.of("eventVisibility", "FOLLOWERS")).andExpect(status().isOk());
        assertThat(visibilityOf(open)).isEqualTo("PUBLIC");
        assertThat(visibilityOf(following)).isEqualTo("FOLLOWERS");
    }

    @Test
    void anOldClient_withoutTheFlag_stillCannotWidenIt() throws Exception {
        UserAccount ana = testData.createUser();
        mine(ana, Map.of("eventVisibility", "FRIENDS")).andExpect(status().isOk());

        UUID id = create(ana, event(Map.of("visibility", "PUBLIC")));
        assertThat(visibilityOf(id)).isEqualTo("FRIENDS");
        assertThat(customOf(id)).isFalse();
    }

    @Test
    void editing_sheChoosesForThisEvent_andNullFollowsTheSettingAgain() throws Exception {
        UserAccount ana = testData.createUser();
        mine(ana, Map.of("eventVisibility", "FRIENDS")).andExpect(status().isOk());
        UUID id = create(ana, event(Map.of()));

        edit(ana, id, Map.of("visibility", "PUBLIC")).andExpect(status().isOk())
                .andExpect(jsonPath("$.visibility").value("PUBLIC"))
                .andExpect(jsonPath("$.customVisibility").value(true));
        mine(ana, Map.of("eventVisibility", "FOLLOWERS")).andExpect(status().isOk());
        assertThat(visibilityOf(id)).isEqualTo("PUBLIC");

        Map<String, Object> follow = new LinkedHashMap<>();
        follow.put("visibility", null);
        edit(ana, id, follow).andExpect(status().isOk())
                .andExpect(jsonPath("$.visibility").value("FOLLOWERS"))
                .andExpect(jsonPath("$.customVisibility").value(false));
        mine(ana, Map.of("eventVisibility", "PUBLIC")).andExpect(status().isOk());
        assertThat(visibilityOf(id)).isEqualTo("PUBLIC");

        edit(ana, id, Map.of("visibility", "COMMUNITY")).andExpect(status().isBadRequest());
    }

    @Test
    void inACommunity_aMemberNarrowsIt_onlyItsCaptainsOpenIt_andTheSettingKeepsBoth() throws Exception {
        UserAccount owner = testData.createUser();
        Community community = testData.createCommunity(owner);
        UserAccount member = testData.createUser();
        communityService.joinCommunity(community.getPublicId(), member);

        UUID narrowed = create(member, event(Map.of("communityId", community.getPublicId(), "visibility", "COMMUNITY",
                "customVisibility", true)));
        community(owner, community, Map.of("eventVisibility", "COMMUNITY")).andExpect(status().isOk());

        mockMvc.perform(post("/api/events").with(auth.bearer(member)).contentType(MediaType.APPLICATION_JSON)
                        .content(json(io.github.yagogefaell.asaltamontes.support.TestDataFactory.publishable(event(Map.of("communityId", community.getPublicId(), "visibility", "PUBLIC",
                                "customVisibility", true))))))
                .andExpect(status().isForbidden());
        UUID opened = create(owner, event(Map.of("communityId", community.getPublicId(), "visibility", "PUBLIC",
                "customVisibility", true)));
        UUID following = create(member, event(Map.of("communityId", community.getPublicId())));
        edit(member, following, Map.of("visibility", "PUBLIC")).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/events/" + following).with(auth.bearer(member)))
                .andExpect(jsonPath("$.visibilityChoices").value(org.hamcrest.Matchers.contains("COMMUNITY")));
        mockMvc.perform(get("/api/events/" + following).with(auth.bearer(owner)))
                .andExpect(jsonPath("$.visibilityChoices").value(org.hamcrest.Matchers.contains("PUBLIC", "COMMUNITY")));
        edit(member, following, Map.of("visibility", "FOLLOWERS")).andExpect(status().isBadRequest());

        community(owner, community, Map.of("eventVisibility", "PUBLIC")).andExpect(status().isOk());
        assertThat(visibilityOf(narrowed)).isEqualTo("COMMUNITY"); // the member chose it: opening the community keeps it
        assertThat(visibilityOf(opened)).isEqualTo("PUBLIC");
        assertThat(visibilityOf(following)).isEqualTo("PUBLIC");
    }

    @Test
    void theOwnerMayLetAnyMemberOpenItsEvents_notAModerator() throws Exception {
        UserAccount owner = testData.createUser();
        Community community = testData.createCommunity(owner);
        UserAccount member = testData.createUser();
        communityService.joinCommunity(community.getPublicId(), member);
        UserAccount moderator = testData.createUser();
        communityService.joinCommunity(community.getPublicId(), moderator);
        moderation.changeRole(community.getPublicId(), moderator.getUsername(), CommunityRole.MODERATOR, owner);
        community(owner, community, Map.of("eventVisibility", "COMMUNITY")).andExpect(status().isOk())
                .andExpect(jsonPath("$.membersOpenEvents").value(false));

        community(moderator, community, Map.of("membersOpenEvents", true)).andExpect(status().isForbidden());
        community(owner, community, Map.of("membersOpenEvents", "sí")).andExpect(status().isBadRequest());
        community(owner, community, Map.of("membersOpenEvents", true)).andExpect(status().isOk())
                .andExpect(jsonPath("$.membersOpenEvents").value(true));

        UUID opened = create(member, event(Map.of("communityId", community.getPublicId(), "visibility", "PUBLIC",
                "customVisibility", true)));
        assertThat(visibilityOf(opened)).isEqualTo("PUBLIC");
        UUID following = create(member, event(Map.of("communityId", community.getPublicId())));
        mockMvc.perform(get("/api/events/" + following).with(auth.bearer(member)))
                .andExpect(jsonPath("$.visibilityChoices").value(org.hamcrest.Matchers.contains("PUBLIC", "COMMUNITY")));
        mockMvc.perform(get("/api/communities/me").with(auth.bearer(member)))
                .andExpect(jsonPath("$.content[0].membersOpenEvents").value(true));
    }

    private Map<String, Object> event(Map<String, Object> extra) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("title", testData.uniqueName("Elegida"));
        body.put("type", "MEETUP");
        body.put("timezone", "Europe/Madrid");
        body.put("startsAt", Instant.now().plus(Duration.ofDays(2)).truncatedTo(ChronoUnit.SECONDS).toString());
        body.putAll(extra);
        return body;
    }

    private UUID create(UserAccount user, Map<String, Object> body) throws Exception {
        String response = mockMvc.perform(post("/api/events").with(auth.bearer(user))
                        .contentType(MediaType.APPLICATION_JSON).content(json(io.github.yagogefaell.asaltamontes.support.TestDataFactory.publishable(body))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return UUID.fromString(objectMapper.readTree(response).get("id").asText());
    }

    private ResultActions edit(UserAccount user, UUID id, Map<String, Object> changes) throws Exception {
        return mockMvc.perform(patch("/api/events/" + id).with(auth.bearer(user))
                .contentType(MediaType.APPLICATION_JSON).content(json(changes)));
    }

    private ResultActions mine(UserAccount user, Map<String, Object> changes) throws Exception {
        return mockMvc.perform(patch("/api/users/me").with(auth.bearer(user))
                .contentType(MediaType.APPLICATION_JSON).content(json(changes)));
    }

    private ResultActions community(UserAccount user, Community community, Map<String, Object> changes) throws Exception {
        return mockMvc.perform(patch("/api/communities/" + community.getPublicId()).with(auth.bearer(user))
                .contentType(MediaType.APPLICATION_JSON).content(json(changes)));
    }

    private String visibilityOf(UUID id) {
        return jdbc.queryForObject("SELECT visibility FROM events WHERE public_id = ?", String.class, id);
    }

    private boolean customOf(UUID id) {
        return Boolean.TRUE.equals(jdbc.queryForObject("SELECT visibility_custom FROM events WHERE public_id = ?", Boolean.class, id));
    }
}
