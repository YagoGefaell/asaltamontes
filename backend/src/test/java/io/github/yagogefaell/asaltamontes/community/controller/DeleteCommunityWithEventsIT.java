package io.github.yagogefaell.asaltamontes.community.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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

import io.github.yagogefaell.asaltamontes.community.domain.Community;
import io.github.yagogefaell.asaltamontes.community.service.CommunityService;
import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;

/**
 * BUG-152 (Yago, 2026-12-07): a community with events can be deleted. The ones not over are cancelled and the people going
 * are told. The community stays as a hidden row, so the past events keep who could see them: nobody new sees a
 * members-only one, and the expelled stay out.
 */
class DeleteCommunityWithEventsIT extends AbstractIntegrationTest {

    @Autowired private JdbcTemplate jdbc;
    @Autowired private CommunityService communityService;

    @Test
    void theOwnerDeletesIt_theFutureEventsAreCancelledWithNotice_andThePastOnesKeepWhoSawThem() throws Exception {
        UserAccount owner = testData.createUser();
        UserAccount member = testData.createUser();
        UserAccount expelled = testData.createUser();
        UserAccount friendOfMember = testData.createUser();
        Community community = testData.createCommunity(owner);
        join(member, community);
        join(expelled, community);
        friends(member, friendOfMember);

        UUID signed = create(owner, Map.of("communityId", community.getPublicId(), "hostedByCommunity", true));
        UUID pastPublic = create(owner, Map.of("communityId", community.getPublicId(), "hostedByCommunity", true, "visibility", "PUBLIC", "customVisibility", true));
        UUID pastMembersOnly = create(member, Map.of("communityId", community.getPublicId(), "visibility", "COMMUNITY", "customVisibility", true));
        mockMvc.perform(post("/api/events/" + signed + "/join").with(auth.bearer(member))).andExpect(status().isOk());
        mockMvc.perform(post("/api/events/" + pastMembersOnly + "/join").with(auth.bearer(expelled))).andExpect(status().isOk());
        moveToThePast(pastPublic);
        moveToThePast(pastMembersOnly);
        // Expelled after the event: she was going, but she is out of it
        mockMvc.perform(post("/api/communities/" + community.getPublicId() + "/members/" + expelled.getUsername() + "/ban")
                .with(auth.bearer(owner)).contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"Acoso\"}"))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/events/" + pastMembersOnly).with(auth.bearer(expelled))).andExpect(status().isNotFound());

        mockMvc.perform(delete("/api/communities/" + community.getPublicId()).with(auth.bearer(owner)))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/communities/" + community.getPublicId()).with(auth.bearer(owner))).andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/communities/" + community.getPublicId()).with(auth.bearer(owner))).andExpect(status().isNotFound());
        assertThat(row(signed)).containsEntry("status", "CANCELLED").containsEntry("cancel_reason", "La comunidad se ha borrado");
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM notifications n JOIN users u ON u.id = n.recipient_id WHERE n.type = 'EVENT_CANCELLED' AND n.target_ref = ? AND u.username = ?",
                Integer.class, signed.toString(), member.getUsername())).isEqualTo(1));

        // The past ones stay as they were
        assertThat(row(pastPublic)).containsEntry("status", "SCHEDULED").containsEntry("visibility", "PUBLIC");
        assertThat(row(pastMembersOnly)).containsEntry("status", "SCHEDULED").containsEntry("visibility", "COMMUNITY");
        mockMvc.perform(get("/api/events/" + pastMembersOnly).with(auth.bearer(member))).andExpect(status().isOk());
        // Nobody new sees the members-only one, and the expelled still does not
        mockMvc.perform(get("/api/events/" + pastMembersOnly).with(auth.bearer(friendOfMember))).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/events/" + pastMembersOnly).with(auth.bearer(expelled))).andExpect(status().isNotFound());
        // The deleted community is not shown on them: no name, seal or link
        mockMvc.perform(get("/api/events/" + pastPublic).with(auth.bearer(friendOfMember))).andExpect(status().isOk())
                .andExpect(jsonPath("$.communityName").doesNotExist())
                .andExpect(jsonPath("$.communityVerified").value(false));

        // Its name is free for a new community
        assertThat(jdbc.queryForObject("SELECT deleted_at IS NOT NULL FROM communities WHERE id = ?", Boolean.class, community.getId())).isTrue();
        mockMvc.perform(post("/api/communities").with(auth.bearer(member)).contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("name", community.getName(), "description", "Otra", "place", testData.placeJson())))).andExpect(status().isCreated());
    }

    @Test
    void removingItFromTheModerationPanel_doesTheSame() throws Exception {
        UserAccount owner = testData.createUser();
        Community community = testData.createCommunity(owner);
        UUID upcoming = create(owner, Map.of("communityId", community.getPublicId(), "hostedByCommunity", true));

        assertThat(communityService.removeForModeration(community.getId())).isTrue();
        assertThat(communityService.removeForModeration(community.getId())).isFalse();

        assertThat(row(upcoming)).containsEntry("status", "CANCELLED");
        // Removed by the moderation, its name and its links are not freed: nobody takes them at once
        mockMvc.perform(get("/api/communities/" + community.getPublicId()).with(auth.bearer(owner))).andExpect(status().isNotFound());
        mockMvc.perform(post("/api/communities").with(auth.bearer(owner)).contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("name", community.getName(), "description", "Otra", "place", testData.placeJson())))).andExpect(status().isConflict());
    }

    private void join(UserAccount user, Community community) throws Exception {
        mockMvc.perform(post("/api/communities/" + community.getPublicId() + "/join").with(auth.bearer(user)))
                .andExpect(status().is2xxSuccessful());
    }

    private void friends(UserAccount a, UserAccount b) throws Exception {
        mockMvc.perform(post("/api/users/follow/{u}", b.getUsername()).with(auth.bearer(a))).andExpect(status().isOk());
        mockMvc.perform(post("/api/users/follow/{u}", a.getUsername()).with(auth.bearer(b))).andExpect(status().isOk());
    }

    private void moveToThePast(UUID id) {
        jdbc.update("UPDATE events SET starts_at = now() - interval '3 days', ends_at = NULL WHERE public_id = ?", id);
    }

    private Map<String, Object> row(UUID id) {
        return jdbc.queryForMap("SELECT status, cancel_reason, community_id, hosted_by_community, visibility FROM events WHERE public_id = ?", id);
    }

    private UUID create(UserAccount user, Map<String, Object> extra) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("title", testData.uniqueName("Quedada"));
        body.put("type", "MEETUP");
        body.put("timezone", "Europe/Madrid");
        body.put("startsAt", Instant.now().plus(Duration.ofDays(2)).truncatedTo(ChronoUnit.SECONDS).toString());
        body.putAll(extra);
        String response = mockMvc.perform(post("/api/events").with(auth.bearer(user))
                        .contentType(MediaType.APPLICATION_JSON).content(json(io.github.yagogefaell.asaltamontes.support.TestDataFactory.publishable(body))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return UUID.fromString(objectMapper.readTree(response).get("id").asText());
    }
}
