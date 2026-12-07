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
 * are told; every event leaves the community (the past ones keep their history), and none is left wider than it was.
 */
class DeleteCommunityWithEventsIT extends AbstractIntegrationTest {

    @Autowired private JdbcTemplate jdbc;
    @Autowired private CommunityService communityService;

    @Test
    void theOwnerDeletesIt_theFutureEventsAreCancelledWithNotice_andThePastOnesLeaveIt() throws Exception {
        UserAccount owner = testData.createUser();
        UserAccount member = testData.createUser();
        Community community = testData.createCommunity(owner);
        mockMvc.perform(post("/api/communities/" + community.getPublicId() + "/join").with(auth.bearer(member)))
                .andExpect(status().is2xxSuccessful());

        UUID signed = create(owner, Map.of("communityId", community.getPublicId(), "hostedByCommunity", true));
        UUID membersOnly = create(member, Map.of("communityId", community.getPublicId(), "visibility", "COMMUNITY", "customVisibility", true));
        UUID pastPublic = create(owner, Map.of("communityId", community.getPublicId(), "hostedByCommunity", true, "visibility", "PUBLIC", "customVisibility", true));
        UUID pastMembersOnly = create(member, Map.of("communityId", community.getPublicId(), "visibility", "COMMUNITY", "customVisibility", true));
        mockMvc.perform(post("/api/events/" + signed + "/join").with(auth.bearer(member))).andExpect(status().isOk());
        moveToThePast(pastPublic);
        moveToThePast(pastMembersOnly);

        mockMvc.perform(delete("/api/communities/" + community.getPublicId()).with(auth.bearer(owner)))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/communities/" + community.getPublicId()).with(auth.bearer(owner))).andExpect(status().isNotFound());
        assertThat(row(signed)).containsEntry("status", "CANCELLED").containsEntry("cancel_reason", "La comunidad se ha borrado");
        assertThat(row(membersOnly)).containsEntry("status", "CANCELLED");
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM notifications n JOIN users u ON u.id = n.recipient_id WHERE n.type = 'EVENT_CANCELLED' AND n.target_ref = ? AND u.username = ?",
                Integer.class, signed.toString(), member.getUsername())).isEqualTo(1));

        // Out of the community, nobody signs them, and none is visible to more people than before
        for (UUID id : new UUID[] { signed, membersOnly, pastPublic, pastMembersOnly }) {
            assertThat(row(id)).containsEntry("community_id", null).containsEntry("hosted_by_community", false);
        }
        assertThat(row(pastPublic)).containsEntry("status", "SCHEDULED").containsEntry("visibility", "PUBLIC");
        assertThat(row(pastMembersOnly)).containsEntry("status", "SCHEDULED").containsEntry("visibility", "FRIENDS");
        assertThat(row(membersOnly)).containsEntry("visibility", "FRIENDS");
        // The past one keeps its people
        mockMvc.perform(get("/api/events/" + pastMembersOnly).with(auth.bearer(member))).andExpect(status().isOk())
                .andExpect(jsonPath("$.communityName").doesNotExist());
    }

    @Test
    void removingItFromTheModerationPanel_doesTheSame() throws Exception {
        UserAccount owner = testData.createUser();
        Community community = testData.createCommunity(owner);
        UUID upcoming = create(owner, Map.of("communityId", community.getPublicId(), "hostedByCommunity", true));

        assertThat(communityService.removeForModeration(community.getId())).isTrue();

        assertThat(row(upcoming)).containsEntry("status", "CANCELLED").containsEntry("community_id", null);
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
                        .contentType(MediaType.APPLICATION_JSON).content(json(body)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return UUID.fromString(objectMapper.readTree(response).get("id").asText());
    }
}
