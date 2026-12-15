package io.github.yagogefaell.asaltamontes.user.deletion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;

import io.github.yagogefaell.asaltamontes.community.domain.Community;
import io.github.yagogefaell.asaltamontes.community.service.CommunityService;
import io.github.yagogefaell.asaltamontes.event.domain.EventType;
import io.github.yagogefaell.asaltamontes.event.domain.EventVisibility;
import io.github.yagogefaell.asaltamontes.event.dto.CreateEventDto;
import io.github.yagogefaell.asaltamontes.event.service.EventService;
import io.github.yagogefaell.asaltamontes.message.service.MessageService;
import io.github.yagogefaell.asaltamontes.post.dto.CreateCommentDto;
import io.github.yagogefaell.asaltamontes.post.dto.CreatePostDto;
import io.github.yagogefaell.asaltamontes.post.service.PostService;
import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.support.TestDataFactory;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import io.github.yagogefaell.asaltamontes.user.service.BlockService;
import io.github.yagogefaell.asaltamontes.user.service.FollowService;
import jakarta.servlet.http.Cookie;

/** T24c: deleting an account. Grace period (deactivated and hidden, recoverable by logging in), then the purge job. */
class AccountDeletionIT extends AbstractIntegrationTest {

    @Autowired private JdbcTemplate jdbc;
    @Autowired @Qualifier("notificationExecutor") private ThreadPoolTaskExecutor notificationExecutor;
    @Autowired private AccountPurgeJob job;
    @Autowired private AccountPurgeService purgeService;
    @Autowired private PostService postService;
    @Autowired private FollowService followService;
    @Autowired private BlockService blockService;
    @Autowired private CommunityService communityService;
    @Autowired private EventService eventService;
    @Autowired private MessageService messageService;

    // ---------------------------------------------------------------- request

    @Test
    void request_needsThePassword_andDeactivatesTheAccount() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        followService.followUser(bea.getId(), ana.getUsername());
        UUID post = postService.create(ana, new CreatePostDto(null, "hola desde el monte", null)).id();
        Cookie session = loginCookie(ana);
        String access = accessTokenOf(ana);
        assertThat(feedOf(bea)).contains(post.toString());

        // Wrong, missing or empty confirmation: the same 403, and nothing changes
        deletion(ana, Map.of("password", "not-the-password")).andExpect(status().isForbidden());
        deletion(ana, Map.of()).andExpect(status().isForbidden());
        deletion(ana, Map.of("password", "")).andExpect(status().isForbidden());
        assertThat(pending(ana)).isFalse();

        deletion(ana, Map.of("password", TestDataFactory.DEFAULT_PASSWORD))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.scheduledFor").exists())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("Max-Age=0")));

        assertThat(pending(ana)).isTrue();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM refresh_sessions WHERE user_id = ? AND revoked_at IS NULL", Integer.class, ana.getId())).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM admin_audit_log WHERE actor_id = ? AND action = 'ACCOUNT_DELETION_REQUESTED'", Integer.class, ana.getId())).isEqualTo(1);
        assertThat(mail.sentTo(ana.getEmail()).get(mail.sentTo(ana.getEmail()).size() - 1).subject()).contains("se eliminará");

        // She is out: her token and her session are dead at once
        mockMvc.perform(get("/api/users/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + access)).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/auth/refresh").cookie(session)).andExpect(status().isUnauthorized());

        // ... and nobody sees her: profile, search, her posts, the feed of her followers, the lists
        mockMvc.perform(get("/api/users/" + ana.getUsername()).with(auth.bearer(bea))).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/users/search").param("query", ana.getUsername()).with(auth.bearer(bea)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content.length()").value(0));
        mockMvc.perform(get("/api/users/" + ana.getUsername() + "/posts").with(auth.bearer(bea))).andExpect(status().isNotFound());
        assertThat(feedOf(bea)).doesNotContain(post.toString());
        mockMvc.perform(get("/api/users/followers/" + ana.getUsername()).with(auth.bearer(bea)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content.length()").value(0));
        mockMvc.perform(get("/api/users/following").with(auth.bearer(bea)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content.length()").value(0));
        // Nobody can follow her or write to her
        mockMvc.perform(post("/api/users/follow/" + ana.getUsername()).with(auth.bearer(testData.createUser()))).andExpect(status().isNotFound());
        mockMvc.perform(post("/api/conversations/private").with(auth.bearer(bea)).contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("username", ana.getUsername())))).andExpect(status().isNotFound());
    }

    @Test
    void request_hidesHerEventsMembershipsAndPlaceInLists() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        UUID event = newEvent(ana, null).id();
        eventService.join(event, bea);
        UUID otherEvent = newEvent(bea, null).id();
        eventService.join(otherEvent, ana);
        Community community = testData.createCommunity(bea);
        communityService.joinCommunity(community.getPublicId(), ana);
        UUID group = testData.createGroup(bea, ana);
        mockMvc.perform(get("/api/events/" + event).with(auth.bearer(bea))).andExpect(status().isOk());

        deletion(ana, Map.of("password", TestDataFactory.DEFAULT_PASSWORD)).andExpect(status().isAccepted());

        // Her event is gone for everybody, and so is she in what she attends, in the members and in the groups
        mockMvc.perform(get("/api/events/" + event).with(auth.bearer(bea))).andExpect(status().isNotFound());
        assertThat(mockMvc.perform(get("/api/events").with(auth.bearer(bea))).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString()).doesNotContain(event.toString());
        assertThat(mockMvc.perform(get("/api/events/" + otherEvent + "/attendees").with(auth.bearer(bea))).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString()).doesNotContain(ana.getUsername());
        assertThat(mockMvc.perform(get("/api/communities/" + community.getPublicId() + "/members").with(auth.bearer(bea)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).doesNotContain(ana.getUsername());
        assertThat(mockMvc.perform(get("/api/conversations/" + group).with(auth.bearer(bea))).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString()).doesNotContain(ana.getUsername());
        // Nothing was deleted yet: logging in brings it all back
        login(ana.getUsername(), TestDataFactory.DEFAULT_PASSWORD).andExpect(status().isOk());
        mockMvc.perform(get("/api/events/" + event).with(auth.bearer(bea))).andExpect(status().isOk());
    }

    @Test
    void request_asksTheDeletionOnlyOnce_andAnAdministratorWhoIsTheLastOneIsRefused() throws Exception {
        UserAccount ana = testData.createUser();
        jdbc.update("UPDATE users SET role = 'USER' WHERE role = 'ADMIN'");
        jdbc.update("UPDATE users SET role = 'ADMIN' WHERE id = ?", ana.getId());

        deletion(ana, Map.of("password", TestDataFactory.DEFAULT_PASSWORD)).andExpect(status().isConflict());
        assertThat(pending(ana)).isFalse();
    }

    /** BUG-89: two administrators deleting themselves at the same time must leave one of them. */
    @Test
    void request_twoAdministratorsAtOnce_oneOfThemIsRefused() throws Exception {
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            for (int round = 0; round < 10; round++) {
                UserAccount ana = testData.createUser();
                UserAccount bea = testData.createUser();
                jdbc.update("UPDATE users SET role = 'USER' WHERE role = 'ADMIN'");
                jdbc.update("UPDATE users SET role = 'ADMIN' WHERE id IN (?, ?)", ana.getId(), bea.getId());

                java.util.concurrent.CyclicBarrier barrier = new java.util.concurrent.CyclicBarrier(2);
                java.util.function.Function<UserAccount, java.util.concurrent.Callable<Integer>> attempt = user -> () -> {
                    barrier.await();
                    return deletion(user, Map.of("password", TestDataFactory.DEFAULT_PASSWORD))
                            .andReturn().getResponse().getStatus();
                };
                java.util.List<Integer> statuses = new java.util.ArrayList<>();
                for (java.util.concurrent.Future<Integer> f : pool.invokeAll(java.util.List.of(attempt.apply(ana), attempt.apply(bea)))) {
                    statuses.add(f.get());
                }

                assertThat(statuses).as("round %d", round).containsExactlyInAnyOrder(202, 409);
                assertThat(jdbc.queryForObject("SELECT count(*) FROM users WHERE role = 'ADMIN' AND deletion_requested_at IS NULL",
                        Integer.class)).as("round %d", round).isEqualTo(1);
            }
        } finally {
            pool.shutdownNow();
        }
    }

    // ---------------------------------------------------------------- recovery

    @Test
    void loggingInDuringTheGracePeriod_recoversTheAccount() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        deletion(ana, Map.of("password", TestDataFactory.DEFAULT_PASSWORD)).andExpect(status().isAccepted());

        // A wrong password does not recover anything
        login(ana.getUsername(), "wrong-password").andExpect(status().isUnauthorized());
        assertThat(pending(ana)).isTrue();

        login(ana.getUsername(), TestDataFactory.DEFAULT_PASSWORD).andExpect(status().isOk());

        assertThat(pending(ana)).isFalse();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM admin_audit_log WHERE actor_id = ? AND action = 'ACCOUNT_RECOVERED'", Integer.class, ana.getId())).isEqualTo(1);
        assertThat(mail.sentTo(ana.getEmail()).get(mail.sentTo(ana.getEmail()).size() - 1).subject()).contains("sigue activa");
        mockMvc.perform(get("/api/users/" + ana.getUsername()).with(auth.bearer(bea))).andExpect(status().isOk());
        // A recovered account is not purged, even if the job runs past her original date
        assertThat(purgeService.purge(ana.getId())).isFalse();
    }

    @Test
    void afterTheGracePeriod_loginIsRefused_theJobPurges_andThePurgedAccountCannotComeBack() throws Exception {
        UserAccount ana = testData.createUser();
        deletion(ana, Map.of("password", TestDataFactory.DEFAULT_PASSWORD)).andExpect(status().isAccepted());
        jdbc.update("UPDATE users SET deletion_requested_at = now() - interval '15 days' WHERE id = ?", ana.getId());

        // Too late, even before the job runs: same answer as a wrong password
        login(ana.getUsername(), TestDataFactory.DEFAULT_PASSWORD).andExpect(status().isUnauthorized());
        assertThat(pending(ana)).isTrue();

        assertThat(job.purgeDue()).isGreaterThanOrEqualTo(1);

        assertThat(jdbc.queryForObject("SELECT deleted_at IS NOT NULL FROM users WHERE id = ?", Boolean.class, ana.getId())).isTrue();
        login(ana.getUsername(), TestDataFactory.DEFAULT_PASSWORD).andExpect(status().isUnauthorized());
        assertThat(purgeService.purge(ana.getId())).isFalse(); // idempotent
        assertThat(jdbc.queryForObject("SELECT count(*) FROM admin_audit_log WHERE target_user_id = ? AND action = 'ACCOUNT_PURGED'", Integer.class, ana.getId())).isEqualTo(1);
    }

    @Test
    void anAccountStillInsideTheGracePeriod_isNotPurged() throws Exception {
        UserAccount ana = testData.createUser();
        deletion(ana, Map.of("password", TestDataFactory.DEFAULT_PASSWORD)).andExpect(status().isAccepted());
        jdbc.update("UPDATE users SET deletion_requested_at = now() - interval '13 days' WHERE id = ?", ana.getId());

        job.purgeDue();

        assertThat(purgeService.purge(ana.getId())).isFalse();
        assertThat(jdbc.queryForObject("SELECT deleted_at FROM users WHERE id = ?", java.sql.Timestamp.class, ana.getId())).isNull();
        assertThat(jdbc.queryForObject("SELECT username FROM users WHERE id = ?", String.class, ana.getId())).isEqualTo(ana.getUsername());
    }

    // ---------------------------------------------------------------- the purge

    @Test
    void purge_anonymisesTheAccount_andLeavesNoOrphansNorBrokenContentOfOthers() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        UserAccount carla = testData.createUser();
        UserAccount dave = testData.createUser();
        String oldUsername = ana.getUsername();
        String oldEmail = ana.getEmail();
        jdbc.update("UPDATE users SET last_active_on = current_date WHERE id = ?", ana.getId());

        // Social graph and counters
        followService.followUser(ana.getId(), bea.getUsername());
        followService.followUser(carla.getId(), ana.getUsername());
        blockService.block(ana.getId(), dave.getUsername());
        jdbc.update("UPDATE user_profiles SET bio = 'mi bio privada', city = 'Vigo', phone_number = '600000000' WHERE user_id = ?", ana.getId());

        // Posts: hers (with a like and a comment of bea) and her like and comment on carla's
        UUID anaPost = postService.create(ana, new CreatePostDto(null, "post de ana", null)).id();
        postService.like(bea, anaPost);
        postService.comment(bea, anaPost, new CreateCommentDto("bien!"));
        UUID carlaPost = postService.create(carla, new CreatePostDto(null, "post de carla", null)).id();
        postService.like(ana, carlaPost);
        postService.comment(ana, carlaPost, new CreateCommentDto("ole"));
        assertThat(counters(carlaPost)).containsExactly(1L, 1L);

        // Communities: one she owns with members, one she owns alone, one she only belongs to
        Community shared = testData.createCommunity(ana);
        communityService.joinCommunity(shared.getPublicId(), bea);
        communityService.joinCommunity(shared.getPublicId(), carla);
        Community alone = testData.createCommunity(ana);
        Community others = testData.createCommunity(carla);
        communityService.joinCommunity(others.getPublicId(), ana);
        // Archived chats (T65c): the one of the community she owns alone goes with it
        UUID aloneChat = testData.createArchivedCommunityChat(alone);
        testData.addArchivedMessage(aloneChat, ana, "sola");

        // Groups and a private chat
        UUID group = testData.createGroup(ana, bea, carla);
        UUID dm = testData.createPrivateConversation(ana, bea);
        messageService.processIncomingMessage(dm, ana.getId(), "hola bea");
        messageService.processIncomingMessage(dm, bea.getId(), "hola ana");

        // Events: one she organizes (bea goes), one she goes to (carla's, two places with her own, bea waits)
        UUID anaEvent = newEvent(ana, null).id();
        eventService.join(anaEvent, bea);
        UUID carlaEvent = newEvent(carla, 2).id(); // the organizer takes one place
        eventService.join(carlaEvent, ana);
        eventService.join(carlaEvent, bea);
        assertThat(attendanceOf(carlaEvent, bea)).isEqualTo("WAITLIST");

        deletion(ana, Map.of("password", TestDataFactory.DEFAULT_PASSWORD)).andExpect(status().isAccepted());
        jdbc.update("UPDATE users SET deletion_requested_at = now() - interval '15 days' WHERE id = ?", ana.getId());
        awaitNotificationsDrained(); // BUG-90: late async notifications would insert rows after the purge
        assertThat(job.purgeDue()).isGreaterThanOrEqualTo(1);
        // The purge itself cancels her events (EventCancelled, async after commit): let those land before looking
        awaitNotificationsDrained();

        // Tombstone: nothing personal left in the row or the profile
        Map<String, Object> user = jdbc.queryForMap("SELECT username, email, password_hash, is_verified, deleted_at FROM users WHERE id = ?", ana.getId());
        assertThat((String) user.get("username")).startsWith("deleted-").isNotEqualTo(oldUsername);
        assertThat((String) user.get("email")).endsWith("@deleted.invalid").isNotEqualTo(oldEmail);
        assertThat(user.get("password_hash")).isNull();
        assertThat(user.get("deleted_at")).isNotNull();
        assertThat(jdbc.queryForObject("SELECT last_active_on FROM users WHERE id = ?", java.sql.Date.class, ana.getId())).isNull();
        Map<String, Object> profile = jdbc.queryForMap("SELECT full_name, bio, city, phone_number, avatar_media_id FROM user_profiles WHERE user_id = ?", ana.getId());
        assertThat(profile.get("full_name")).isEqualTo("Usuaria eliminada");
        assertThat(profile.get("bio")).isNull();
        assertThat(profile.get("city")).isNull();
        assertThat(profile.get("phone_number")).isNull();

        // Deleted: sessions, tokens, graph, blocks, memberships, her posts, comments and likes (with the counters of the others)
        for (String sql : new String[] {
                "SELECT count(*) FROM user_follow WHERE follower_id = ? OR following_id = ?",
                "SELECT count(*) FROM user_blocks WHERE blocker_id = ? OR blocked_id = ?",
                "SELECT count(*) FROM notifications WHERE recipient_id = ? OR actor_id = ?",
                "SELECT count(*) FROM refresh_sessions WHERE user_id = ? OR user_id = ?",
                "SELECT count(*) FROM account_tokens WHERE user_id = ? OR user_id = ?",
                "SELECT count(*) FROM community_members WHERE user_account_id = ? OR user_account_id = ?",
                "SELECT count(*) FROM posts WHERE author_id = ? OR author_id = ?",
                "SELECT count(*) FROM post_comments WHERE author_id = ? OR author_id = ?",
                "SELECT count(*) FROM post_likes WHERE user_id = ? OR user_id = ?"}) {
            assertThat(jdbc.queryForObject(sql, Integer.class, ana.getId(), ana.getId())).as(sql).isZero();
        }
        assertThat(counters(carlaPost)).containsExactly(0L, 0L);
        assertThat(followers(bea)).isZero();
        assertThat(following(carla)).isZero();

        // Communities: ownership passed on; the one nobody else was in is gone with its chat; the other lost a member
        assertThat(roleIn(shared, bea)).isEqualTo("OWNER");
        assertThat(jdbc.queryForObject("SELECT member_count FROM communities WHERE id = ?", Long.class, shared.getId())).isEqualTo(2L);
        // Hidden, not wiped (BUG-152), and its name freed as if she had deleted it
        assertThat(jdbc.queryForObject("SELECT deleted_at IS NOT NULL AND name <> ? FROM communities WHERE id = ?", Boolean.class,
                alone.getName(), alone.getId())).isTrue();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM conversations WHERE public_id = ?", Integer.class, aloneChat)).isZero();
        assertThat(jdbc.queryForObject("SELECT member_count FROM communities WHERE id = ?", Long.class, others.getId())).isEqualTo(1L);

        // The group lives on with an administrator, and its system messages no longer name her
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM conversation_participants p JOIN conversations c ON c.id = p.conversation_id
                WHERE c.public_id = ? AND p.role = 'ADMIN'""", Integer.class, group)).isEqualTo(1);
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM conversation_participants p JOIN conversations c ON c.id = p.conversation_id
                WHERE c.public_id = ? AND p.user_id = ?""", Integer.class, group, ana.getId())).isZero();
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM messages m JOIN conversations c ON c.id = m.conversation_id
                WHERE c.public_id = ? AND (m.content ILIKE ? OR m.system_payload::text ILIKE ?)""", Integer.class,
                group, "%" + oldUsername + "%", "%" + oldUsername + "%")).isZero();
        assertThat(jdbc.queryForObject("SELECT last_message FROM conversations WHERE public_id = ?", String.class, group))
                .doesNotContain(oldUsername);

        // Her private chat and the messages she wrote stay for bea, from the anonymous account
        assertThat(jdbc.queryForObject("SELECT count(*) FROM messages WHERE sender_id = ? AND content = 'hola bea'", Integer.class, ana.getId())).isEqualTo(1);
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM conversation_participants p JOIN conversations c ON c.id = p.conversation_id
                WHERE c.public_id = ? AND p.user_id = ?""", Integer.class, dm, bea.getId())).isEqualTo(1);

        // Events: the one she organized is cancelled; the one she went to gave her place to the waitlist
        assertThat(jdbc.queryForObject("SELECT status FROM events WHERE public_id = ?", String.class, anaEvent)).isEqualTo("CANCELLED");
        assertThat(attendanceOf(carlaEvent, ana)).isEqualTo("CANCELLED");
        assertThat(attendanceOf(carlaEvent, bea)).isEqualTo("GOING");

        // What others see: not found, not listed
        mockMvc.perform(get("/api/users/" + oldUsername).with(auth.bearer(bea))).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/users/search").param("query", "deleted-").with(auth.bearer(bea)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content.length()").value(0));
    }

    @Test
    void purge_ofAFailingAccount_rollsBackAsAWhole_andTheJobGoesOn() throws Exception {
        UserAccount ana = testData.createUser();
        UUID post = postService.create(ana, new CreatePostDto(null, "ana", null)).id();
        deletion(ana, Map.of("password", TestDataFactory.DEFAULT_PASSWORD)).andExpect(status().isAccepted());
        jdbc.update("UPDATE users SET deletion_requested_at = now() - interval '15 days' WHERE id = ?", ana.getId());
        // A trigger that makes the last statement of the purge fail
        jdbc.execute("CREATE OR REPLACE FUNCTION fail_purge() RETURNS trigger AS $$ BEGIN RAISE EXCEPTION 'boom'; END $$ LANGUAGE plpgsql");
        jdbc.execute("CREATE TRIGGER fail_purge_" + ana.getId() + " BEFORE UPDATE OF deleted_at ON users FOR EACH ROW WHEN (NEW.id = " + ana.getId() + ") EXECUTE FUNCTION fail_purge()");
        try {
            job.purgeDue(); // does not throw: it logs and keeps going

            // Nothing was half done: her post is still there and she is still pending
            assertThat(jdbc.queryForObject("SELECT count(*) FROM posts WHERE public_id = ?", Integer.class, post)).isEqualTo(1);
            assertThat(pending(ana)).isTrue();
            assertThat(jdbc.queryForObject("SELECT deleted_at FROM users WHERE id = ?", java.sql.Timestamp.class, ana.getId())).isNull();
        } finally {
            jdbc.execute("DROP TRIGGER fail_purge_" + ana.getId() + " ON users");
        }
        // Next run succeeds
        job.purgeDue();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM posts WHERE public_id = ?", Integer.class, post)).isZero();
    }

    /** BUG-111: purging the latest actor of a group must not take the group (and the other actors) with her. */
    @Test
    void purge_ofTheLatestActorOfAGroup_keepsTheGroupForTheOthers() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        UserAccount carla = testData.createUser();
        UserAccount dora = testData.createUser();
        for (UserAccount follower : new UserAccount[] {bea, carla, dora}) {
            followService.followUser(follower.getId(), ana.getUsername());
            int expected = follower == bea ? 1 : follower == carla ? 2 : 3;
            await().atMost(java.time.Duration.ofSeconds(10)).untilAsserted(() -> assertThat(jdbc.queryForObject(
                    "SELECT coalesce(sum(actor_count), 0) FROM notifications WHERE recipient_id = ?", Integer.class, ana.getId())).isEqualTo(expected));
        }
        awaitNotificationsDrained();

        // The group carries text of the latest actor (the excerpt of a comment): it must not outlive her
        jdbc.update("UPDATE notifications SET payload = payload || '{\"excerpt\":\"texto de dora\"}'::jsonb WHERE recipient_id = ?", ana.getId());

        // Dora (the latest) leaves for good
        deletion(dora, Map.of("password", TestDataFactory.DEFAULT_PASSWORD)).andExpect(status().isAccepted());
        jdbc.update("UPDATE users SET deletion_requested_at = now() - interval '15 days' WHERE id = ?", dora.getId());
        assertThat(job.purgeDue()).isGreaterThanOrEqualTo(1);

        Map<String, Object> group = jdbc.queryForMap(
                "SELECT actor_id, actor_count, payload->'recentActorIds' AS recent FROM notifications WHERE recipient_id = ? AND type = 'NEW_FOLLOWER'", ana.getId());
        assertThat(group.get("actor_count")).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT payload::text FROM notifications WHERE recipient_id = ?", String.class, ana.getId())).doesNotContain("texto de dora");
        assertThat(group.get("actor_id")).isEqualTo(carla.getId());
        assertThat(group.get("recent").toString().replace(" ", "")).isEqualTo("[" + carla.getId() + "," + bea.getId() + "]");

        // A middle actor leaving is taken out of the group too
        deletion(carla, Map.of("password", TestDataFactory.DEFAULT_PASSWORD)).andExpect(status().isAccepted());
        jdbc.update("UPDATE users SET deletion_requested_at = now() - interval '15 days' WHERE id = ?", carla.getId());
        assertThat(job.purgeDue()).isGreaterThanOrEqualTo(1);
        group = jdbc.queryForMap(
                "SELECT actor_id, actor_count, payload->'recentActorIds' AS recent FROM notifications WHERE recipient_id = ? AND type = 'NEW_FOLLOWER'", ana.getId());
        assertThat(group.get("actor_count")).isEqualTo(1);
        assertThat(group.get("actor_id")).isEqualTo(bea.getId());

        // The last one: nobody left, the group goes
        deletion(bea, Map.of("password", TestDataFactory.DEFAULT_PASSWORD)).andExpect(status().isAccepted());
        jdbc.update("UPDATE users SET deletion_requested_at = now() - interval '15 days' WHERE id = ?", bea.getId());
        assertThat(job.purgeDue()).isGreaterThanOrEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM notifications WHERE recipient_id = ?", Integer.class, ana.getId())).isZero();
    }

    // ---------------------------------------------------------------- helpers

    private ResultActions deletion(UserAccount user, Map<String, Object> body) throws Exception {
        return mockMvc.perform(post("/api/users/me/deletion").with(auth.bearer(user)).contentType(MediaType.APPLICATION_JSON).content(json(body)));
    }

    private ResultActions login(String username, String password) throws Exception {
        return mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("username", username, "password", password))));
    }

    private Cookie loginCookie(UserAccount user) throws Exception {
        String setCookie = login(user.getUsername(), TestDataFactory.DEFAULT_PASSWORD).andExpect(status().isOk())
                .andReturn().getResponse().getHeader(HttpHeaders.SET_COOKIE);
        return new Cookie("refreshToken", setCookie.substring(setCookie.indexOf('=') + 1, setCookie.indexOf(';')));
    }

    private String accessTokenOf(UserAccount user) {
        return auth.loginAs(user);
    }

    private String feedOf(UserAccount viewer) throws Exception {
        return mockMvc.perform(get("/api/feed").with(auth.bearer(viewer))).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private boolean pending(UserAccount user) {
        return Boolean.TRUE.equals(jdbc.queryForObject("SELECT deletion_requested_at IS NOT NULL FROM users WHERE id = ?", Boolean.class, user.getId()));
    }

    private java.util.List<Long> counters(UUID post) {
        return jdbc.query("SELECT like_count, comment_count FROM posts WHERE public_id = ?",
                (rs, i) -> java.util.List.of(rs.getLong(1), rs.getLong(2)), post).get(0);
    }

    /** The notification listeners are async + AFTER_COMMIT: wait until none is queued or running. */
    private void awaitNotificationsDrained() {
        await().atMost(java.time.Duration.ofSeconds(10)).until(() ->
                notificationExecutor.getThreadPoolExecutor().getQueue().isEmpty() && notificationExecutor.getActiveCount() == 0);
    }

    private long followers(UserAccount user) {
        return jdbc.queryForObject("SELECT followers_count FROM user_profiles WHERE user_id = ?", Long.class, user.getId());
    }

    private long following(UserAccount user) {
        return jdbc.queryForObject("SELECT following_count FROM user_profiles WHERE user_id = ?", Long.class, user.getId());
    }

    private String roleIn(Community community, UserAccount user) {
        return jdbc.queryForObject("SELECT role FROM community_members WHERE community_id = ? AND user_account_id = ?", String.class, community.getId(), user.getId());
    }

    private String attendanceOf(UUID event, UserAccount user) {
        return jdbc.queryForObject("SELECT status FROM event_attendees WHERE event_id = (SELECT id FROM events WHERE public_id = ?) AND user_id = ?", String.class, event, user.getId());
    }

    private io.github.yagogefaell.asaltamontes.event.dto.EventDetailsDto newEvent(UserAccount organizer, Integer capacity) {
        return eventService.create(TestDataFactory.publishable(new CreateEventDto(
                testData.uniqueName("Quedada"), null, EventType.MEETUP, Instant.now().plus(3, ChronoUnit.DAYS), null,
                "Europe/Madrid", "Parking", null, null, "Vigo", null, null, capacity, EventVisibility.PUBLIC, null)), organizer);
    }
}
