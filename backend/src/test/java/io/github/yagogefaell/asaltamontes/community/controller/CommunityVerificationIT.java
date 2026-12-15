package io.github.yagogefaell.asaltamontes.community.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;

import com.fasterxml.jackson.databind.JsonNode;

import io.github.yagogefaell.asaltamontes.community.domain.Community;
import io.github.yagogefaell.asaltamontes.community.service.CommunityService;
import io.github.yagogefaell.asaltamontes.event.domain.EventType;
import io.github.yagogefaell.asaltamontes.event.domain.EventVisibility;
import io.github.yagogefaell.asaltamontes.event.dto.CreateEventDto;
import io.github.yagogefaell.asaltamontes.event.service.EventService;
import io.github.yagogefaell.asaltamontes.post.dto.CreatePostDto;
import io.github.yagogefaell.asaltamontes.post.service.PostService;
import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;

/** T33a: asking for the seal, the admin queue, where {@code verified} shows and when the seal is lost. */
class CommunityVerificationIT extends AbstractIntegrationTest {

    @Autowired private JdbcTemplate jdbc;
    @Autowired private CommunityService communityService;
    @Autowired private PostService postService;
    @Autowired private EventService eventService;

    // ---------------------------------------------------------------- who may ask

    @Test
    void onlyTheOwnerAsks_andWhoCannotSeeTheCommunityGets404() throws Exception {
        UserAccount owner = testData.createUser();
        UserAccount mod = testData.createUser();
        UserAccount member = testData.createUser();
        UserAccount stranger = testData.createUser();
        Community community = testData.createCommunity(owner);
        communityService.joinCommunity(community.getPublicId(), mod);
        communityService.joinCommunity(community.getPublicId(), member);
        jdbc.update("UPDATE community_members SET role = 'MODERATOR' WHERE user_account_id = ? AND community_id = ?", mod.getId(), community.getId());
        String body = "{\"reason\":\"Somos el club\",\"link\":\"https://club.example/\"}";

        mockMvc.perform(post(url(community)).contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isUnauthorized());
        ask(mod, community, body).andExpect(status().isForbidden());
        ask(member, community, body).andExpect(status().isForbidden());
        ask(stranger, community, body).andExpect(status().isForbidden()); // public: she sees it, she is not the owner
        mockMvc.perform(get(url(community)).with(auth.bearer(mod))).andExpect(status().isForbidden());

        jdbc.update("UPDATE communities SET visibility = 'PRIVATE' WHERE id = ?", community.getId());
        ask(stranger, community, body).andExpect(status().isNotFound());
        mockMvc.perform(get(url(community)).with(auth.bearer(stranger))).andExpect(status().isNotFound());
        jdbc.update("UPDATE communities SET visibility = 'PUBLIC' WHERE id = ?", community.getId());

        mockMvc.perform(get(url(community)).with(auth.bearer(owner))).andExpect(status().isNoContent());
        ask(owner, community, body).andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.reason").value("Somos el club"))
                .andExpect(jsonPath("$.link").value("https://club.example/"));
        mockMvc.perform(get(url(community)).with(auth.bearer(owner))).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"));
        mockMvc.perform(get("/api/communities/missing-slug/verification-request").with(auth.bearer(owner))).andExpect(status().isNotFound());
    }

    @Test
    void validation_andOnePendingAtATime() throws Exception {
        UserAccount owner = testData.createUser();
        Community community = testData.createCommunity(owner);

        ask(owner, community, "{\"reason\":\"\"}").andExpect(status().isBadRequest());
        ask(owner, community, "{\"reason\":\"" + "a".repeat(1001) + "\"}").andExpect(status().isBadRequest());
        ask(owner, community, "{\"reason\":\"x\",\"link\":\"javascript:alert(1)\"}").andExpect(status().isBadRequest());
        ask(owner, community, "{\"reason\":\"x\",\"link\":\"ftp://club.example/\"}").andExpect(status().isBadRequest());
        ask(owner, community, "{\"reason\":\"x\",\"link\":\"https://" + "a".repeat(300) + "\"}").andExpect(status().isBadRequest());
        assertThat(requests(community)).isZero();

        ask(owner, community, "{\"reason\":\"sin enlace\"}").andExpect(status().isCreated()).andExpect(jsonPath("$.link").doesNotExist());
        ask(owner, community, "{\"reason\":\"otra\"}").andExpect(status().isConflict());
        assertThat(requests(community)).isEqualTo(1);
    }

    @Test
    void twoRequestsAtOnce_leaveASinglePendingOne() throws Exception {
        UserAccount owner = testData.createUser();
        Community community = testData.createCommunity(owner);
        var pool = java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            var tasks = java.util.List.<java.util.concurrent.Callable<Integer>>of(
                    () -> ask(owner, community, "{\"reason\":\"a\"}").andReturn().getResponse().getStatus(),
                    () -> ask(owner, community, "{\"reason\":\"b\"}").andReturn().getResponse().getStatus());
            var statuses = new java.util.ArrayList<Integer>();
            for (var f : pool.invokeAll(tasks)) {
                statuses.add(f.get());
            }
            assertThat(statuses).containsExactlyInAnyOrder(201, 409);
        } finally {
            pool.shutdown();
        }
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM community_verification_requests WHERE community_id = ? AND status = 'PENDING'",
                Integer.class, community.getId())).isEqualTo(1);
    }

    // ---------------------------------------------------------------- admin

    @Test
    void onlyAnAdmin_usesTheQueue() throws Exception {
        UserAccount owner = testData.createUser();
        Community community = testData.createCommunity(owner);
        ask(owner, community, "{\"reason\":\"club\"}").andExpect(status().isCreated());
        String id = pendingId(community);
        UserAccount user = testData.createUser();
        UserAccount mod = staff("MODERATOR");

        for (UserAccount who : new UserAccount[] {user, mod}) {
            mockMvc.perform(get("/api/admin/verification-requests").with(auth.bearer(who))).andExpect(status().isForbidden());
            mockMvc.perform(post("/api/admin/verification-requests/" + id + "/approve").with(auth.bearer(who))).andExpect(status().isForbidden());
            mockMvc.perform(post("/api/admin/verification-requests/" + id + "/reject").with(auth.bearer(who))
                    .contentType(MediaType.APPLICATION_JSON).content("{\"note\":\"no\"}")).andExpect(status().isForbidden());
            mockMvc.perform(post("/api/admin/communities/" + community.getSlug() + "/unverify").with(auth.bearer(who))).andExpect(status().isForbidden());
        }
        mockMvc.perform(get("/api/admin/verification-requests")).andExpect(status().isUnauthorized());
        assertThat(verified(community)).isFalse();
    }

    @Test
    void theQueue_listsPendingOldestFirst_withOpaqueCursor_andShowsReasonLinkAndRequester() throws Exception {
        UserAccount admin = staff("ADMIN");
        jdbc.update("UPDATE community_verification_requests SET status = 'CANCELLED' WHERE status = 'PENDING'");
        UserAccount o1 = testData.createUser();
        UserAccount o2 = testData.createUser();
        UserAccount o3 = testData.createUser();
        Community c1 = testData.createCommunity(o1);
        Community c2 = testData.createCommunity(o2);
        Community c3 = testData.createCommunity(o3);
        ask(o1, c1, "{\"reason\":\"uno\",\"link\":\"https://uno.example\"}").andExpect(status().isCreated());
        ask(o2, c2, "{\"reason\":\"dos\"}").andExpect(status().isCreated());
        ask(o3, c3, "{\"reason\":\"tres\"}").andExpect(status().isCreated());

        JsonNode page1 = body(mockMvc.perform(get("/api/admin/verification-requests?limit=2").with(auth.bearer(admin))).andExpect(status().isOk()));
        assertThat(page1.get("items")).hasSize(2);
        JsonNode first = page1.get("items").get(0);
        assertThat(first.get("id").asText()).isEqualTo(pendingId(c1));
        assertThat(first.get("reason").asText()).isEqualTo("uno");
        assertThat(first.get("link").asText()).isEqualTo("https://uno.example");
        assertThat(first.get("requesterUsername").asText()).isEqualTo(o1.getUsername());
        assertThat(first.get("community").get("slug").asText()).isEqualTo(c1.getSlug());
        assertThat(first.has("communityId")).isFalse();
        assertThat(page1.get("items").get(1).get("id").asText()).isEqualTo(pendingId(c2));

        JsonNode page2 = body(mockMvc.perform(get("/api/admin/verification-requests?limit=2&before=" + page1.get("nextBefore").asText())
                .with(auth.bearer(admin))).andExpect(status().isOk()));
        assertThat(page2.get("items")).hasSize(1);
        assertThat(page2.get("items").get(0).get("id").asText()).isEqualTo(pendingId(c3));
        assertThat(page2.get("nextBefore").isNull()).isTrue();
        mockMvc.perform(get("/api/admin/verification-requests?before=basura").with(auth.bearer(admin))).andExpect(status().isBadRequest());
    }

    @Test
    void approve_showsTheSealEverywhere_andAuditsIt() throws Exception {
        UserAccount admin = staff("ADMIN");
        UserAccount owner = testData.createUser();
        UserAccount fan = testData.createUser();
        Community community = testData.createCommunity(owner);
        communityService.joinCommunity(community.getPublicId(), fan);
        UUID postId = postService.create(owner, new CreatePostDto(community.getSlug(), "hola", null)).id();
        UUID eventId = eventService.create(io.github.yagogefaell.asaltamontes.support.TestDataFactory.publishable(new CreateEventDto(testData.uniqueName("Quedada"), null, EventType.MEETUP,
                java.time.Instant.now().plus(3, java.time.temporal.ChronoUnit.DAYS), null, "Europe/Madrid", "Parking", null, null,
                "Vigo", null, null, null, EventVisibility.PUBLIC, community.getPublicId())), owner).id();
        assertThat(sealsSeenBy(fan, community, postId, eventId)).containsOnly(false);

        ask(owner, community, "{\"reason\":\"club\"}").andExpect(status().isCreated());
        approve(admin, pendingId(community)).andExpect(status().isNoContent());

        assertThat(verified(community)).isTrue();
        assertThat(sealsSeenBy(fan, community, postId, eventId)).containsOnly(true);
        assertThat(sealsSeenBy(owner, community, postId, eventId)).containsOnly(true);
        assertThat(audit(community, "COMMUNITY_VERIFIED")).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT status FROM community_verification_requests WHERE community_id = ?", String.class, community.getId()))
                .isEqualTo("APPROVED");
        // Already verified: no new request
        ask(owner, community, "{\"reason\":\"otra\"}").andExpect(status().isConflict());
    }

    @Test
    void reject_needsANote_startsTheCooldown_andIsResolvedOnce() throws Exception {
        UserAccount admin = staff("ADMIN");
        UserAccount owner = testData.createUser();
        Community community = testData.createCommunity(owner);
        ask(owner, community, "{\"reason\":\"club\"}").andExpect(status().isCreated());
        String id = pendingId(community);

        reject(admin, id, "{\"note\":\"\"}").andExpect(status().isBadRequest());
        reject(admin, id, "{}").andExpect(status().isBadRequest());
        reject(admin, id, "{\"note\":\"" + "n".repeat(501) + "\"}").andExpect(status().isBadRequest());
        reject(admin, id, "{\"note\":\"Falta información\"}").andExpect(status().isNoContent());
        reject(admin, id, "{\"note\":\"otra vez\"}").andExpect(status().isConflict());
        approve(admin, id).andExpect(status().isConflict());
        assertThat(verified(community)).isFalse();
        assertThat(audit(community, "COMMUNITY_VERIFY_REJECTED")).isEqualTo(1);

        mockMvc.perform(get(url(community)).with(auth.bearer(owner))).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"))
                .andExpect(jsonPath("$.resolutionNote").value("Falta información"))
                .andExpect(jsonPath("$.canRequestAgainAt").exists());
        ask(owner, community, "{\"reason\":\"de nuevo\"}").andExpect(status().isConflict());

        // After the cooldown she can ask again
        jdbc.update("UPDATE community_verification_requests SET resolved_at = now() - interval '31 days' WHERE community_id = ?", community.getId());
        ask(owner, community, "{\"reason\":\"de nuevo\"}").andExpect(status().isCreated());
    }

    @Test
    void unverify_takesTheSealAway_andAuditsIt() throws Exception {
        UserAccount admin = staff("ADMIN");
        UserAccount owner = testData.createUser();
        Community community = testData.createCommunity(owner);
        mockMvc.perform(post("/api/admin/communities/" + community.getSlug() + "/unverify").with(auth.bearer(admin))).andExpect(status().isConflict());
        verify(community, owner);

        mockMvc.perform(post("/api/admin/communities/" + community.getSlug() + "/unverify").with(auth.bearer(admin))).andExpect(status().isNoContent());
        assertThat(verified(community)).isFalse();
        assertThat(audit(community, "COMMUNITY_UNVERIFIED")).isEqualTo(1);
        mockMvc.perform(post("/api/admin/communities/missing-slug/unverify").with(auth.bearer(admin))).andExpect(status().isNotFound());
    }

    // ---------------------------------------------------------------- loss of the seal

    @Test
    void renaming_losesTheSeal_andCancelsThePendingRequest_butOtherEditsDoNot() throws Exception {
        UserAccount owner = testData.createUser();
        Community community = testData.createCommunity(owner);
        verify(community, owner);

        patchCommunity(owner, community, "{\"description\":\"nueva\",\"city\":\"Vigo\",\"visibility\":\"PRIVATE\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.verified").value(true));
        assertThat(verified(community)).isTrue();
        assertThat(audit(community, "COMMUNITY_UNVERIFIED_AUTO")).isZero();
        // Same name: nothing changes
        patchCommunity(owner, community, "{\"name\":\"" + community.getName() + "\"}").andExpect(status().isOk());
        assertThat(verified(community)).isTrue();

        // A change of case only also counts
        patchCommunity(owner, community, "{\"name\":\"" + community.getName().toUpperCase() + "\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.verified").value(false));
        assertThat(verified(community)).isFalse();
        assertThat(audit(community, "COMMUNITY_UNVERIFIED_AUTO")).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT actor_id FROM admin_audit_log WHERE target_public_id = ? AND action = 'COMMUNITY_UNVERIFIED_AUTO'",
                Long.class, community.getPublicId())).isEqualTo(owner.getId());

        // A pending request does not survive a rename either
        ask(owner, community, "{\"reason\":\"club\"}").andExpect(status().isCreated());
        patchCommunity(owner, community, "{\"name\":\"" + testData.uniqueName("otro") + "\"}").andExpect(status().isOk());
        assertThat(jdbc.queryForObject("SELECT status FROM community_verification_requests WHERE community_id = ? ORDER BY id DESC LIMIT 1",
                String.class, community.getId())).isEqualTo("CANCELLED");
        assertThat(audit(community, "COMMUNITY_UNVERIFIED_AUTO")).isEqualTo(1);
    }

    @Test
    void renamingACommunityWithoutSeal_leavesNoNoiseInTheLog() throws Exception {
        UserAccount owner = testData.createUser();
        Community community = testData.createCommunity(owner);
        patchCommunity(owner, community, "{\"name\":\"" + testData.uniqueName("nuevo") + "\"}").andExpect(status().isOk());
        assertThat(audit(community, "COMMUNITY_UNVERIFIED_AUTO")).isZero();
    }

    @Test
    void transferringOwnership_losesTheSeal() throws Exception {
        UserAccount owner = testData.createUser();
        UserAccount next = testData.createUser();
        Community community = testData.createCommunity(owner);
        communityService.joinCommunity(community.getPublicId(), next);
        verify(community, owner);
        ask(testData.createUser(), community, "{\"reason\":\"x\"}").andExpect(status().isForbidden());

        mockMvc.perform(post("/api/communities/" + community.getPublicId() + "/transfer-ownership/" + next.getUsername()).with(auth.bearer(owner)))
                .andExpect(status().isNoContent());

        assertThat(verified(community)).isFalse();
        assertThat(audit(community, "COMMUNITY_UNVERIFIED_AUTO")).isEqualTo(1);
        // The new owner can ask again
        ask(next, community, "{\"reason\":\"ahora es mía\"}").andExpect(status().isCreated());
    }

    @Test
    void theOwnerDeletingHerAccount_losesTheSeal_andCancelsThePendingRequest() throws Exception {
        UserAccount owner = testData.createUser();
        UserAccount next = testData.createUser();
        Community community = testData.createCommunity(owner);
        communityService.joinCommunity(community.getPublicId(), next);
        verify(community, owner);

        communityService.withdrawAccount(owner.getId());

        assertThat(verified(community)).isFalse();
        assertThat(audit(community, "COMMUNITY_UNVERIFIED_AUTO")).isEqualTo(1);

        // And a pending request of a community that changes hands is cancelled too
        UserAccount owner2 = testData.createUser();
        UserAccount next2 = testData.createUser();
        Community other = testData.createCommunity(owner2);
        communityService.joinCommunity(other.getPublicId(), next2);
        ask(owner2, other, "{\"reason\":\"club\"}").andExpect(status().isCreated());
        communityService.withdrawAccount(owner2.getId());
        assertThat(jdbc.queryForObject("SELECT status FROM community_verification_requests WHERE community_id = ?", String.class, other.getId()))
                .isEqualTo("CANCELLED");
    }

    @Test
    void approvingWhileTheCommunityIsRenamed_neitherDeadlocksNorLeavesTheSeal() throws Exception {
        UserAccount admin = staff("ADMIN");
        UserAccount owner = testData.createUser();
        Community community = testData.createCommunity(owner);
        ask(owner, community, "{\"reason\":\"club\"}").andExpect(status().isCreated());
        String id = pendingId(community);
        String newName = testData.uniqueName("renombrada");
        var pool = java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            var tasks = java.util.List.<java.util.concurrent.Callable<Integer>>of(
                    () -> approve(admin, id).andReturn().getResponse().getStatus(),
                    () -> patchCommunity(owner, community, "{\"name\":\"" + newName + "\"}").andReturn().getResponse().getStatus());
            for (var f : pool.invokeAll(tasks, 20, java.util.concurrent.TimeUnit.SECONDS)) {
                assertThat(f.isCancelled()).isFalse();
                assertThat(f.get()).isIn(200, 204, 409);
            }
        } finally {
            pool.shutdown();
        }
        // Whichever went first, a renamed community does not keep (or get) the seal
        assertThat(verified(community)).isFalse();
    }

    // ---------------------------------------------------------------- privacy

    @Test
    void publicDtos_carryOnlyTheFlag_andAnotherCommunitysRequestIs404() throws Exception {
        UserAccount owner = testData.createUser();
        UserAccount other = testData.createUser();
        Community community = testData.createCommunity(owner);
        Community theirs = testData.createCommunity(other);
        ask(owner, community, "{\"reason\":\"secreto-motivo\",\"link\":\"https://secreto.example\"}").andExpect(status().isCreated());
        verifyDirect(community);

        for (String path : new String[] {"/api/communities/" + community.getSlug(), "/api/communities?query=" + community.getName(),
                "/api/communities/me"}) {
            String text = mockMvc.perform(get(path).with(auth.bearer(other))).andReturn().getResponse().getContentAsString();
            assertThat(text).doesNotContain("secreto").doesNotContain("verifiedAt").doesNotContain("reason");
        }
        // Her request is not readable through another community
        mockMvc.perform(get(url(theirs)).with(auth.bearer(owner))).andExpect(status().isForbidden());
        mockMvc.perform(get(url(theirs)).with(auth.bearer(other))).andExpect(status().isNoContent());
        assertThat(searchVerified(other, community)).isTrue();
        assertThat(myVerified(owner, community)).isTrue();
    }

    // ---------------------------------------------------------------- helpers

    private String url(Community community) {
        return "/api/communities/" + community.getSlug() + "/verification-request";
    }

    private ResultActions ask(UserAccount user, Community community, String body) throws Exception {
        return mockMvc.perform(post(url(community)).with(auth.bearer(user)).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions approve(UserAccount admin, String id) throws Exception {
        return mockMvc.perform(post("/api/admin/verification-requests/" + id + "/approve").with(auth.bearer(admin)));
    }

    private ResultActions reject(UserAccount admin, String id, String body) throws Exception {
        return mockMvc.perform(post("/api/admin/verification-requests/" + id + "/reject").with(auth.bearer(admin))
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions patchCommunity(UserAccount actor, Community community, String body) throws Exception {
        return mockMvc.perform(patch("/api/communities/" + community.getPublicId()).with(auth.bearer(actor))
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    /** Asks and approves through the API. */
    private void verify(Community community, UserAccount owner) throws Exception {
        UserAccount admin = staff("ADMIN");
        ask(owner, community, "{\"reason\":\"club\"}").andExpect(status().isCreated());
        approve(admin, pendingId(community)).andExpect(status().isNoContent());
        assertThat(verified(community)).isTrue();
    }

    private void verifyDirect(Community community) {
        jdbc.update("UPDATE communities SET verified_at = now() WHERE id = ?", community.getId());
    }

    private UserAccount staff(String role) {
        UserAccount user = testData.createUser();
        jdbc.update("UPDATE users SET role = ? WHERE id = ?", role, user.getId());
        return user;
    }

    private String pendingId(Community community) {
        return jdbc.queryForObject("SELECT public_id::text FROM community_verification_requests WHERE community_id = ? AND status = 'PENDING'",
                String.class, community.getId());
    }

    private boolean verified(Community community) {
        return jdbc.queryForObject("SELECT verified_at IS NOT NULL FROM communities WHERE id = ?", Boolean.class, community.getId());
    }

    private int requests(Community community) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM community_verification_requests WHERE community_id = ?", Integer.class, community.getId());
    }

    private int audit(Community community, String action) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM admin_audit_log WHERE target_public_id = ? AND action = ?",
                Integer.class, community.getPublicId(), action);
    }

    private JsonNode body(ResultActions result) throws Exception {
        return objectMapper.readTree(result.andReturn().getResponse().getContentAsString());
    }

    private boolean searchVerified(UserAccount viewer, Community community) throws Exception {
        JsonNode page = body(mockMvc.perform(get("/api/communities?query=" + community.getName()).with(auth.bearer(viewer))));
        return flag(page.has("content") ? page.get("content") : page, community.getSlug());
    }

    private boolean myVerified(UserAccount viewer, Community community) throws Exception {
        JsonNode page = body(mockMvc.perform(get("/api/communities/me").with(auth.bearer(viewer))));
        return flag(page.has("content") ? page.get("content") : page, community.getSlug());
    }

    private static boolean flag(JsonNode list, String slug) {
        for (JsonNode c : list) {
            if (c.get("slug").asText().equals(slug)) {
                return c.get("verified").asBoolean();
            }
        }
        throw new AssertionError("community not listed: " + slug);
    }

    /** The flag as the viewer sees it in the detail, search, her communities, a post of the community and its event. */
    private java.util.List<Boolean> sealsSeenBy(UserAccount viewer, Community community, UUID postId, UUID eventId) throws Exception {
        boolean detail = body(mockMvc.perform(get("/api/communities/" + community.getSlug()).with(auth.bearer(viewer)))).get("verified").asBoolean();
        boolean post = body(mockMvc.perform(get("/api/posts/" + postId).with(auth.bearer(viewer)))).get("community").get("verified").asBoolean();
        boolean event = body(mockMvc.perform(get("/api/events/" + eventId).with(auth.bearer(viewer)))).get("communityVerified").asBoolean();
        JsonNode events = body(mockMvc.perform(get("/api/communities/" + community.getSlug() + "/events").with(auth.bearer(viewer))));
        boolean summary = events.get("content").get(0).get("communityVerified").asBoolean();
        return java.util.List.of(detail, searchVerified(viewer, community), myVerified(viewer, community), post, event, summary);
    }
}
