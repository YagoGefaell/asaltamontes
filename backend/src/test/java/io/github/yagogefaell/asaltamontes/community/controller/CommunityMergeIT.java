package io.github.yagogefaell.asaltamontes.community.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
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
import io.github.yagogefaell.asaltamontes.community.domain.CommunityVisibility;
import io.github.yagogefaell.asaltamontes.community.dto.CreateCommunityDto;
import io.github.yagogefaell.asaltamontes.community.service.CommunityService;
import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;

/**
 * T66 (D-052.16): merging a duplicated community into another from the panel. Members in both with different roles,
 * expelled ones, silenced ones, future and past events with attendees, posts and requests; the redirect; ADMIN only.
 */
class CommunityMergeIT extends AbstractIntegrationTest {

    private static final Instant SOON = Instant.now().plus(20, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);

    @Autowired private JdbcTemplate jdbc;
    @Autowired private CommunityService communityService;

    @Test
    void onlyAnAdmin_seesThePreview_orMerges() throws Exception {
        UserAccount owner = testData.createUser();
        Community keep = testData.createCommunity(owner);
        Community from = testData.createCommunity(owner);
        UserAccount moderator = testData.createUser();
        jdbc.update("UPDATE users SET role = 'MODERATOR' WHERE id = ?", moderator.getId());

        for (UserAccount user : new UserAccount[] {owner, moderator}) {
            mockMvc.perform(get("/api/admin/communities/" + keep.getSlug() + "/merge-preview").param("fromSlug", from.getSlug())
                    .with(auth.bearer(user))).andExpect(status().isForbidden());
            merge(user, keep, from.getSlug(), null).andExpect(status().isForbidden());
        }
        mockMvc.perform(post("/api/admin/communities/" + keep.getSlug() + "/merge").contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("fromSlug", from.getSlug())))).andExpect(status().isUnauthorized());

        assertThat(jdbc.queryForObject("SELECT merged_into_id IS NULL FROM communities WHERE id = ?", Boolean.class, from.getId())).isTrue();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM admin_audit_log WHERE action = 'COMMUNITY_MERGED' AND target_public_id = ?",
                Integer.class, keep.getPublicId())).isZero();
    }

    @Test
    void merge_movesMembersEventsAndPosts_withoutDuplicates_keepsTheExpulsionsOfTheKeptOne_andRedirects() throws Exception {
        UserAccount admin = admin();
        UserAccount keepOwner = testData.createUser();
        UserAccount fromOwner = testData.createUser();
        Community keep = testData.createCommunity(keepOwner);
        Community from = testData.createCommunity(fromOwner);
        jdbc.update("UPDATE communities SET verified_at = now() WHERE id = ?", keep.getId());

        UserAccount both = testData.createUser();        // member of the kept one, moderator of the absorbed one
        UserAccount onlyFrom = testData.createUser();    // only in the absorbed one
        UserAccount expelled = testData.createUser();    // expelled from the kept one, active in the absorbed one
        UserAccount expelledThere = testData.createUser(); // expelled from the absorbed one only
        UserAccount silenced = testData.createUser();    // silenced in the absorbed one
        UserAccount requester = testData.createUser();   // request left on the absorbed one, public: accepted (BUG-182)
        UserAccount stays = testData.createUser();       // expelled from the absorbed one, member of the kept one
        for (UserAccount user : new UserAccount[] {both, expelled, stays}) {
            communityService.joinCommunity(keep.getPublicId(), user);
        }
        for (UserAccount user : new UserAccount[] {keepOwner, both, onlyFrom, expelled, expelledThere, silenced, stays}) {
            communityService.joinCommunity(from.getPublicId(), user);
        }
        jdbc.update("UPDATE community_members SET role = 'MODERATOR' WHERE community_id = ? AND user_account_id = ?", from.getId(), both.getId());
        mockMvc.perform(post("/api/communities/" + keep.getPublicId() + "/members/" + expelled.getUsername() + "/ban")
                .with(auth.bearer(keepOwner)).contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"spam\"}"))
                .andExpect(status().isNoContent());
        mockMvc.perform(post("/api/communities/" + from.getPublicId() + "/members/" + expelledThere.getUsername() + "/ban")
                .with(auth.bearer(fromOwner)).contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"spam\"}"))
                .andExpect(status().isNoContent());
        jdbc.update("UPDATE community_members SET status = 'BANNED' WHERE community_id = ? AND user_account_id = ?", from.getId(), stays.getId());
        jdbc.update("UPDATE community_members SET status = 'MUTED' WHERE community_id = ? AND user_account_id = ?", from.getId(), silenced.getId());
        jdbc.update("INSERT INTO community_mutes (community_id, user_id) VALUES (?, ?)", from.getId(), silenced.getId());
        jdbc.update("INSERT INTO community_join_requests (public_id, community_id, user_id, created_at) VALUES (?, ?, ?, now())",
                UUID.randomUUID(), from.getId(), requester.getId());

        UUID future = createEvent(fromOwner, from, 1);
        UUID past = createEvent(fromOwner, from, 2);
        for (UserAccount user : new UserAccount[] {onlyFrom, expelled}) {
            mockMvc.perform(post("/api/events/" + future + "/join").with(auth.bearer(user))).andExpect(status().isOk());
        }
        jdbc.update("UPDATE events SET starts_at = now() - interval '10 days' WHERE public_id = ?", past);
        String postId = createPost(fromOwner, from); // the Wall: only its captains post (D-052.7)
        String fromName = from.getName();

        mockMvc.perform(get("/api/admin/communities/" + keep.getSlug() + "/merge-preview").param("fromSlug", from.getSlug())
                        .with(auth.bearer(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.keep.slug").value(keep.getSlug()))
                .andExpect(jsonPath("$.keep.memberCount").value(3))
                .andExpect(jsonPath("$.keep.verified").value(true))
                .andExpect(jsonPath("$.from.memberCount").value(6))
                // onlyFrom, silenced and its owner come in; the kept owner and «both» were in; «expelled» stays out
                .andExpect(jsonPath("$.membersJoining").value(3))
                .andExpect(jsonPath("$.membersInBoth").value(2))
                .andExpect(jsonPath("$.membersExcluded").value(1))
                .andExpect(jsonPath("$.membersBannedOnlyInFrom").value(1))
                .andExpect(jsonPath("$.events").value(2))
                .andExpect(jsonPath("$.upcomingEvents").value(1))
                .andExpect(jsonPath("$.posts").value(1))
                .andExpect(jsonPath("$.joinRequests").value(1))
                .andExpect(jsonPath("$.memberCountAfter").value(7));
        // The preview changes nothing
        assertThat(jdbc.queryForObject("SELECT count(*) FROM community_members WHERE community_id = ?", Integer.class, from.getId())).isEqualTo(8);

        // Vigo: the kept one takes the name of the absorbed one
        merge(admin, keep, from.getSlug(), fromName).andExpect(status().isNoContent());

        assertThat(role(keep, keepOwner)).isEqualTo("OWNER/ACTIVE");
        assertThat(role(keep, both)).isEqualTo("MODERATOR/ACTIVE");
        assertThat(role(keep, fromOwner)).isEqualTo("MODERATOR/ACTIVE");
        assertThat(role(keep, onlyFrom)).isEqualTo("MEMBER/ACTIVE");
        assertThat(role(keep, silenced)).isEqualTo("MEMBER/MUTED");
        assertThat(role(keep, expelled)).isEqualTo("MEMBER/BANNED");
        assertThat(role(keep, expelledThere)).isEqualTo("MEMBER/BANNED");
        assertThat(role(keep, stays)).isEqualTo("MEMBER/ACTIVE");
        assertThat(role(keep, requester)).isEqualTo("MEMBER/ACTIVE");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM community_members WHERE community_id = ? AND role = 'OWNER'",
                Integer.class, keep.getId())).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM community_members WHERE community_id = ?", Integer.class, from.getId())).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM community_mutes WHERE community_id = ? AND user_id = ?",
                Integer.class, keep.getId(), silenced.getId())).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT member_count FROM communities WHERE id = ?", Long.class, keep.getId())).isEqualTo(7L);
        assertThat(jdbc.queryForObject("SELECT member_count FROM communities WHERE id = ?", Long.class, from.getId())).isZero();

        // Events (future and past) and posts are in the kept one; the expelled one lost her place in the future one
        assertThat(jdbc.queryForObject("SELECT count(*) FROM events WHERE community_id = ?", Integer.class, keep.getId())).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM events WHERE community_id = ?", Integer.class, from.getId())).isZero();
        assertThat(jdbc.queryForObject("SELECT a.status FROM event_attendees a JOIN events e ON e.id = a.event_id WHERE e.public_id = ? AND a.user_id = ?",
                String.class, future, expelled.getId())).isEqualTo("CANCELLED");
        assertThat(jdbc.queryForObject("SELECT a.status FROM event_attendees a JOIN events e ON e.id = a.event_id WHERE e.public_id = ? AND a.user_id = ?",
                String.class, future, onlyFrom.getId())).isEqualTo("GOING");
        assertThat(jdbc.queryForObject("SELECT visibility FROM events WHERE public_id = ?", String.class, future)).isEqualTo("COMMUNITY");
        assertThat(jdbc.queryForObject("SELECT community_id FROM posts WHERE public_id = ?::uuid", Long.class, postId)).isEqualTo(keep.getId());
        // BUG-182: the kept one is public, so the request is accepted, in the name of its owner, instead of left pending
        assertThat(jdbc.queryForObject("SELECT count(*) FROM community_join_requests WHERE user_id = ?", Integer.class, requester.getId()))
                .isZero();
        mockMvc.perform(get("/api/communities/me/pending").with(auth.bearer(requester)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mine").isEmpty());
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM notifications WHERE type = 'COMMUNITY_JOIN_APPROVED' AND recipient_id = ? AND actor_id = ?",
                Integer.class, requester.getId(), keepOwner.getId())).isEqualTo(1));

        // Renamed by the administration: the seal stays; the absorbed one freed the name
        assertThat(jdbc.queryForObject("SELECT name FROM communities WHERE id = ?", String.class, keep.getId())).isEqualTo(fromName);
        assertThat(jdbc.queryForObject("SELECT verified_at IS NOT NULL FROM communities WHERE id = ?", Boolean.class, keep.getId())).isTrue();
        assertThat(jdbc.queryForObject("SELECT merged_into_id FROM communities WHERE id = ?", Long.class, from.getId())).isEqualTo(keep.getId());

        String note = jdbc.queryForObject("SELECT note FROM admin_audit_log WHERE action = 'COMMUNITY_MERGED' AND actor_id = ? AND target_public_id = ?",
                String.class, admin.getId(), keep.getPublicId());
        assertThat(note).contains(from.getPublicId().toString()).contains("3 miembros nuevos").contains("2 quedadas");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM admin_audit_log WHERE action = 'COMMUNITY_RENAMED' AND target_public_id = ?",
                Integer.class, keep.getPublicId())).isEqualTo(1);

        // The old slug redirects; the absorbed community is gone from searches and from every action
        mockMvc.perform(get("/api/communities/" + from.getSlug()).with(auth.bearer(onlyFrom)))
                .andExpect(status().isMovedPermanently())
                .andExpect(header().string("Location", "/api/communities/" + keep.getSlug()));
        mockMvc.perform(get("/api/communities/" + keep.getSlug()).with(auth.bearer(onlyFrom)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("MEMBER"));
        mockMvc.perform(get("/api/communities").param("query", "Fusionada " + from.getPublicId()).with(auth.bearer(onlyFrom)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
        mockMvc.perform(post("/api/communities/" + from.getPublicId() + "/join").with(auth.bearer(testData.createUser())))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/communities/" + testData.uniqueName("nope")).with(auth.bearer(onlyFrom)))
                .andExpect(status().isNotFound());

        // Its members now in the kept one are told; the expelled one is not
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM notifications WHERE type = 'COMMUNITY_MERGED' AND target_ref = ?", Integer.class, keep.getSlug()))
                .isEqualTo(5));
        assertThat(jdbc.queryForObject("SELECT payload->>'fromName' FROM notifications WHERE type = 'COMMUNITY_MERGED' AND recipient_id = ?",
                String.class, onlyFrom.getId())).isEqualTo(fromName);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM notifications WHERE type = 'COMMUNITY_MERGED' AND recipient_id = ?",
                Integer.class, expelled.getId())).isZero();

        // Once merged, it cannot be merged again nor take part in another merge
        merge(admin, keep, from.getSlug(), null).andExpect(status().isNotFound());
        merge(admin, keep, keep.getSlug(), null).andExpect(status().isBadRequest());
    }

    @Test
    void expelledOnlyFromTheAbsorbedOne_withoutARowInTheKeptOne_losesHerPlaceInItsPublicEvents() throws Exception {
        // BUG-216: she arrives expelled; as on an expulsion from the app (BUG-160, D-078) she leaves its events
        UserAccount admin = admin();
        UserAccount keepOwner = testData.createUser();
        UserAccount fromOwner = testData.createUser();
        Community keep = testData.createCommunity(keepOwner);
        Community from = testData.createCommunity(fromOwner);
        UserAccount ana = testData.createUser();
        UserAccount stays = testData.createUser(); // expelled from the absorbed one, member of the kept one: she stays
        communityService.joinCommunity(keep.getPublicId(), stays);
        for (UserAccount user : new UserAccount[] {ana, stays}) {
            communityService.joinCommunity(from.getPublicId(), user);
            mockMvc.perform(post("/api/communities/" + from.getPublicId() + "/members/" + user.getUsername() + "/ban")
                    .with(auth.bearer(fromOwner)).contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"spam\"}"))
                    .andExpect(status().isNoContent());
        }
        UUID open = createEvent(keepOwner, keep, 1, "PUBLIC");
        for (UserAccount user : new UserAccount[] {ana, stays}) {
            mockMvc.perform(post("/api/events/" + open + "/join").with(auth.bearer(user))).andExpect(status().isOk());
        }

        merge(admin, keep, from.getSlug(), null).andExpect(status().isNoContent());

        assertThat(role(keep, ana)).isEqualTo("MEMBER/BANNED");
        assertThat(attendance(open, ana)).isEqualTo("CANCELLED");
        assertThat(role(keep, stays)).isEqualTo("MEMBER/ACTIVE");
        assertThat(attendance(open, stays)).isEqualTo("GOING");
    }

    @Test
    void aPrivateCommunity_isNotMergedIntoAPublicOne_itsPostsWouldBeShown() throws Exception {
        UserAccount admin = admin();
        UserAccount owner = testData.createUser();
        Community open = testData.createCommunity(owner);
        Community closed = communityService.create(new CreateCommunityDto(testData.uniqueName("privada"), "x", null, null,
                CommunityVisibility.PRIVATE, testData.place()), owner);

        mockMvc.perform(get("/api/admin/communities/" + open.getSlug() + "/merge-preview").param("fromSlug", closed.getSlug())
                .with(auth.bearer(admin))).andExpect(status().isConflict());
        merge(admin, open, closed.getSlug(), null).andExpect(status().isConflict());
        assertThat(jdbc.queryForObject("SELECT merged_into_id IS NULL FROM communities WHERE id = ?", Boolean.class, closed.getId())).isTrue();

        // The other way round nothing is exposed
        merge(admin, closed, open.getSlug(), null).andExpect(status().isNoContent());
    }

    @Test
    void aRequestToAPrivateCommunity_movesPending_whenMergedIntoAnotherPrivateOne() throws Exception {
        UserAccount admin = admin();
        UserAccount owner = testData.createUser();
        Community keep = communityService.create(new CreateCommunityDto(testData.uniqueName("privada"), "x", null, null,
                CommunityVisibility.PRIVATE, testData.place()), owner);
        Community from = communityService.create(new CreateCommunityDto(testData.uniqueName("privada"), "x", null, null,
                CommunityVisibility.PRIVATE, testData.place()), owner);
        UserAccount requester = testData.createUser();
        mockMvc.perform(post("/api/communities/" + from.getPublicId() + "/join").with(auth.bearer(requester)))
                .andExpect(status().isAccepted());

        mockMvc.perform(get("/api/admin/communities/" + keep.getSlug() + "/merge-preview").param("fromSlug", from.getSlug())
                        .with(auth.bearer(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.joinRequests").value(1))
                .andExpect(jsonPath("$.memberCountAfter").value(1));
        merge(admin, keep, from.getSlug(), null).andExpect(status().isNoContent());

        // Private: still for its captains to decide
        assertThat(jdbc.queryForObject("SELECT community_id FROM community_join_requests WHERE user_id = ?", Long.class, requester.getId()))
                .isEqualTo(keep.getId());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM community_members WHERE community_id = ? AND user_account_id = ?",
                Integer.class, keep.getId(), requester.getId())).isZero();
    }

    @Test
    void aSecondMerge_repointsTheEarlierOne_soItsSlugStillRedirectsInOneHop() throws Exception {
        UserAccount admin = admin();
        UserAccount owner = testData.createUser();
        Community a = testData.createCommunity(owner);
        Community b = testData.createCommunity(owner);
        Community c = testData.createCommunity(owner);

        merge(admin, b, a.getSlug(), null).andExpect(status().isNoContent());
        merge(admin, c, b.getSlug(), null).andExpect(status().isNoContent());

        mockMvc.perform(get("/api/communities/" + a.getSlug()).with(auth.bearer(owner)))
                .andExpect(status().isMovedPermanently())
                .andExpect(header().string("Location", "/api/communities/" + c.getSlug()));
        assertThat(jdbc.queryForObject("SELECT member_count FROM communities WHERE id = ?", Long.class, c.getId())).isEqualTo(1L);
    }

    // ---- helpers ----

    private UserAccount admin() {
        UserAccount admin = testData.createUser();
        jdbc.update("UPDATE users SET role = 'ADMIN' WHERE id = ?", admin.getId());
        return admin;
    }

    private ResultActions merge(UserAccount user, Community keep, String fromSlug, String newName) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("fromSlug", fromSlug);
        if (newName != null) {
            body.put("newName", newName);
        }
        return mockMvc.perform(post("/api/admin/communities/" + keep.getSlug() + "/merge").with(auth.bearer(user))
                .contentType(MediaType.APPLICATION_JSON).content(json(body)));
    }

    private String role(Community community, UserAccount user) {
        return jdbc.queryForObject("SELECT role || '/' || status FROM community_members WHERE community_id = ? AND user_account_id = ?",
                String.class, community.getId(), user.getId());
    }

    private String attendance(UUID event, UserAccount user) {
        return jdbc.queryForObject("SELECT a.status FROM event_attendees a JOIN events e ON e.id = a.event_id WHERE e.public_id = ? AND a.user_id = ?",
                String.class, event, user.getId());
    }

    private UUID createEvent(UserAccount organizer, Community community, int dayOffset) throws Exception {
        return createEvent(organizer, community, dayOffset, "COMMUNITY");
    }

    private UUID createEvent(UserAccount organizer, Community community, int dayOffset, String visibility) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("title", testData.uniqueName("Salida"));
        body.put("type", "MEETUP");
        body.put("timezone", "Europe/Madrid");
        body.put("startsAt", SOON.plus(dayOffset, ChronoUnit.DAYS).toString());
        body.put("meetingPointName", "Punto");
        body.put("city", "Vigo");
        body.put("communityId", community.getPublicId());
        body.put("visibility", visibility);
        String response = mockMvc.perform(post("/api/events").with(auth.bearer(organizer))
                        .contentType(MediaType.APPLICATION_JSON).content(json(io.github.yagogefaell.asaltamontes.support.TestDataFactory.publishable(body))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return UUID.fromString(objectMapper.readTree(response).get("id").asText());
    }

    private String createPost(UserAccount author, Community community) throws Exception {
        return objectMapper.readTree(mockMvc.perform(post("/api/posts").with(auth.bearer(author)).contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("body", "Salida del domingo", "communitySlug", community.getSlug()))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asText();
    }
}
