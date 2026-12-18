package io.github.yagogefaell.asaltamontes.notification;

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
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;

import com.fasterxml.jackson.databind.JsonNode;

import io.github.yagogefaell.asaltamontes.event.domain.EventType;
import io.github.yagogefaell.asaltamontes.event.domain.EventVisibility;
import io.github.yagogefaell.asaltamontes.event.dto.CreateEventDto;
import io.github.yagogefaell.asaltamontes.event.service.EventService;
import io.github.yagogefaell.asaltamontes.notification.domain.NotificationTargetType;
import io.github.yagogefaell.asaltamontes.notification.domain.NotificationType;
import io.github.yagogefaell.asaltamontes.notification.service.NotificationService;
import io.github.yagogefaell.asaltamontes.notification.service.NotificationService.Delivery;
import io.github.yagogefaell.asaltamontes.notification.service.NotificationService.NewNotification;
import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;

/** T40c1: repeated actions on the same thing are one notification while it is unread, or read but from the same day (T117). */
class NotificationAggregationIT extends AbstractIntegrationTest {

    @Autowired private EventService eventService;
    @Autowired private NotificationService notificationService;
    @Autowired private JdbcTemplate jdbc;

    @Test
    void manyJoinsToTheSameEvent_areOneRow_withTheTotalAndTheLatestActors() throws Exception {
        UserAccount organizer = testData.createUser();
        UUID event = newEvent(organizer, 20);
        List<UserAccount> runners = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            UserAccount runner = testData.createUser();
            runners.add(runner);
            join(runner, event);
            awaitActorCount(organizer, i + 1);
        }

        List<JsonNode> items = items(organizer);
        assertThat(items).hasSize(1);
        JsonNode group = items.get(0);
        assertThat(group.get("actorCount").asInt()).isEqualTo(5);
        assertThat(group.get("actor").get("username").asText()).isEqualTo(runners.get(4).getUsername());
        assertThat(group.get("recentActors")).extracting(a -> a.get("username").asText())
                .containsExactly(runners.get(4).getUsername(), runners.get(3).getUsername(), runners.get(2).getUsername());
        assertThat(group.get("target").get("ref").asText()).isEqualTo(event.toString());
        // Internal ids stay inside
        assertThat(group.get("payload").has("recentActorIds")).isFalse();
        assertThat(group.toString()).doesNotContain("recentActorIds");
        mockMvc.perform(get("/api/notifications/unread-count").with(auth.bearer(organizer))).andExpect(jsonPath("$.count").value(1));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM notifications WHERE recipient_id = ?", Integer.class, organizer.getId())).isEqualTo(1);
    }

    @Test
    void anotherEvent_isAnotherRow() throws Exception {
        UserAccount organizer = testData.createUser();
        UUID first = newEvent(organizer, 5);
        UUID second = newEvent(organizer, 5);
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();

        join(ana, first);
        join(bea, first);
        join(ana, second);

        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertThat(items(organizer)).hasSize(2));
        assertThat(items(organizer)).extracting(i -> i.get("actorCount").asInt()).containsExactlyInAnyOrder(2, 1);
        mockMvc.perform(get("/api/notifications/unread-count").with(auth.bearer(organizer))).andExpect(jsonPath("$.count").value(2));
    }

    @Test
    void afterReadingIt_theNextActionTheSameDay_addsToItAndMakesItUnreadAgain() throws Exception {
        UserAccount organizer = testData.createUser();
        UUID event = newEvent(organizer, 5);
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        join(ana, event);
        awaitActorCount(organizer, 1);
        String firstId = items(organizer).get(0).get("id").asText();
        mockMvc.perform(post("/api/notifications/read").with(auth.bearer(organizer)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"ids\":[\"" + firstId + "\"]}")).andExpect(status().isNoContent());

        join(bea, event);

        awaitActorCount(organizer, 2);
        List<JsonNode> items = items(organizer);
        assertThat(items).hasSize(1);
        assertThat(items.get(0).get("id").asText()).isEqualTo(firstId);
        assertThat(items.get(0).get("actorCount").asInt()).isEqualTo(2);
        assertThat(items.get(0).get("actor").get("username").asText()).isEqualTo(bea.getUsername());
        assertThat(items.get(0).get("readAt").isNull()).isTrue();
        mockMvc.perform(get("/api/notifications/unread-count").with(auth.bearer(organizer))).andExpect(jsonPath("$.count").value(1));
    }

    @Test
    void aGroupReadOnAnotherDay_staysAsItIs_andTheNextActionOpensANewRow() {
        UserAccount organizer = testData.createUser();
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        String event = UUID.randomUUID().toString();
        UUID first = notificationService.create(joined(ana, event), List.of(organizer.getId())).get(0).notification().id();
        jdbc.update("UPDATE notifications SET read_at = now(), created_at = now() - interval '2 days' WHERE public_id = ?", first);

        List<Delivery> next = notificationService.create(joined(bea, event), List.of(organizer.getId()));

        assertThat(next).hasSize(1);
        assertThat(next.get(0).notification().id()).isNotEqualTo(first);
        assertThat(next.get(0).notification().actorCount()).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT read_at IS NOT NULL FROM notifications WHERE public_id = ?", Boolean.class, first)).isTrue();
    }

    @Test
    void someoneAlreadyInAGroupReadToday_doesNotMakeItUnreadAgain() {
        UserAccount author = testData.createUser();
        UserAccount ana = testData.createUser();
        String post = UUID.randomUUID().toString();
        NewNotification like = new NewNotification(NotificationType.POST_LIKED, ana.getId(), NotificationTargetType.POST, post, Map.of());
        UUID first = notificationService.create(like, List.of(author.getId())).get(0).notification().id();
        jdbc.update("UPDATE notifications SET read_at = now() WHERE public_id = ?", first);

        // Unlike and like again
        List<Delivery> again = notificationService.create(like, List.of(author.getId()));

        assertThat(again).isEmpty();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM notifications WHERE recipient_id = ? AND read_at IS NULL",
                Integer.class, author.getId())).isZero();
    }

    @Test
    void newFollowersTheSameDay_stayInOneRow_evenIfSheReadItInBetween() {
        UserAccount owner = testData.createUser();
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        UserAccount carol = testData.createUser();
        UUID first = null;
        for (UserAccount follower : List.of(ana, bea, carol)) {
            List<Delivery> made = notificationService.create(new NewNotification(NotificationType.NEW_FOLLOWER, follower.getId(),
                    NotificationTargetType.USER, owner.getUsername(), Map.of()), List.of(owner.getId()));
            assertThat(made).hasSize(1);
            first = first == null ? made.get(0).notification().id() : first;
            assertThat(made.get(0).notification().id()).isEqualTo(first);
            jdbc.update("UPDATE notifications SET read_at = now() WHERE public_id = ?", first);
        }

        assertThat(jdbc.queryForObject("SELECT actor_count FROM notifications WHERE public_id = ?", Integer.class, first)).isEqualTo(3);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM notifications WHERE recipient_id = ?", Integer.class, owner.getId())).isEqualTo(1);
    }

    @Test
    void anUpdatedGroup_keepsItsId_andJumpsToTheTop() {
        UserAccount organizer = testData.createUser();
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        String event = UUID.randomUUID().toString();

        List<Delivery> first = notificationService.create(joined(ana, event), List.of(organizer.getId()));
        notificationService.create(new NewNotification(NotificationType.EVENT_REMINDER, null, NotificationTargetType.EVENT,
                UUID.randomUUID().toString(), Map.of()), List.of(organizer.getId()));
        List<Delivery> second = notificationService.create(joined(bea, event), List.of(organizer.getId()));

        assertThat(second).hasSize(1);
        assertThat(second.get(0).notification().id()).isEqualTo(first.get(0).notification().id());
        assertThat(second.get(0).notification().actorCount()).isEqualTo(2);
        assertThat(second.get(0).notification().actor().username()).isEqualTo(bea.getUsername());
        assertThat(notificationService.list(organizer.getId(), null, 10).items().get(0).id())
                .isEqualTo(first.get(0).notification().id());
    }

    @Test
    void theSameActorAgain_doesNotCountTwice_norPingAgain() {
        UserAccount organizer = testData.createUser();
        UserAccount ana = testData.createUser();
        String event = UUID.randomUUID().toString();

        notificationService.create(joined(ana, event), List.of(organizer.getId()));
        List<Delivery> again = notificationService.create(joined(ana, event), List.of(organizer.getId()));

        assertThat(again).isEmpty();
        assertThat(jdbc.queryForObject("SELECT actor_count FROM notifications WHERE recipient_id = ?", Integer.class, organizer.getId()))
                .isEqualTo(1);
    }

    @Test
    void newFollowers_areGrouped_andFollowUnfollowFollowStaysWithinTheCooldown() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        UserAccount cris = testData.createUser();
        UserAccount dora = testData.createUser();

        mockMvc.perform(post("/api/users/follow/{u}", dora.getUsername()).with(auth.bearer(ana))).andExpect(status().isOk());
        awaitActorCount(dora, 1);
        mockMvc.perform(post("/api/users/follow/{u}", dora.getUsername()).with(auth.bearer(bea))).andExpect(status().isOk());
        awaitActorCount(dora, 2);
        mockMvc.perform(delete("/api/users/follow/{u}", dora.getUsername()).with(auth.bearer(ana))).andExpect(status().isNoContent());
        mockMvc.perform(post("/api/users/follow/{u}", dora.getUsername()).with(auth.bearer(ana))).andExpect(status().isOk());
        mockMvc.perform(post("/api/users/follow/{u}", dora.getUsername()).with(auth.bearer(cris))).andExpect(status().isOk());
        awaitActorCount(dora, 3);

        List<JsonNode> items = items(dora);
        assertThat(items).hasSize(1);
        assertThat(items.get(0).get("type").asText()).isEqualTo("NEW_FOLLOWER");
        assertThat(items.get(0).get("actorCount").asInt()).isEqualTo(3);
        assertThat(items.get(0).get("target").get("ref").asText()).isEqualTo(dora.getUsername());
        mockMvc.perform(get("/api/notifications/unread-count").with(auth.bearer(dora))).andExpect(jsonPath("$.count").value(1));
    }

    @Test
    void aBlockedActor_isNotInTheGroup_norInItsTotal_andComesBackOnUnblock() throws Exception {
        UserAccount organizer = testData.createUser();
        UUID event = newEvent(organizer, 10);
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        UserAccount cris = testData.createUser();
        join(ana, event);
        join(bea, event);
        join(cris, event);
        awaitActorCount(organizer, 3);

        mockMvc.perform(post("/api/users/{u}/block", bea.getUsername()).with(auth.bearer(organizer))).andExpect(status().isNoContent());

        JsonNode group = items(organizer).get(0);
        assertThat(group.get("actorCount").asInt()).isEqualTo(2);
        assertThat(group.get("recentActors")).extracting(a -> a.get("username").asText())
                .containsExactly(cris.getUsername(), ana.getUsername());

        // The latest one blocked too: the group is still there for the one who is left
        mockMvc.perform(post("/api/users/{u}/block", cris.getUsername()).with(auth.bearer(organizer))).andExpect(status().isNoContent());
        group = items(organizer).get(0);
        assertThat(group.get("actorCount").asInt()).isEqualTo(1);
        assertThat(group.get("actor").get("username").asText()).isEqualTo(ana.getUsername());

        // Everybody blocked: hidden and not counted, but not deleted
        mockMvc.perform(post("/api/users/{u}/block", ana.getUsername()).with(auth.bearer(organizer))).andExpect(status().isNoContent());
        assertThat(items(organizer)).isEmpty();
        mockMvc.perform(get("/api/notifications/unread-count").with(auth.bearer(organizer))).andExpect(jsonPath("$.count").value(0));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM notifications WHERE recipient_id = ?", Integer.class, organizer.getId())).isEqualTo(1);

        mockMvc.perform(delete("/api/users/{u}/block", bea.getUsername()).with(auth.bearer(organizer))).andExpect(status().isNoContent());
        group = items(organizer).get(0);
        assertThat(group.get("actorCount").asInt()).isEqualTo(1);
        assertThat(group.get("actor").get("username").asText()).isEqualTo(bea.getUsername());
    }

    /** BUG-109: the total also leaves out blocked actors who are no longer among the latest 3, in both directions. */
    @Test
    void aBlockedActorOutsideTheLatestThree_isNotInTheTotal() throws Exception {
        UserAccount organizer = testData.createUser();
        UUID event = newEvent(organizer, 10);
        List<UserAccount> runners = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            UserAccount runner = testData.createUser();
            runners.add(runner);
            join(runner, event);
            awaitActorCount(organizer, i + 1);
        }

        // Oldest one, out of recentActors: blocked by the recipient
        mockMvc.perform(post("/api/users/{u}/block", runners.get(0).getUsername()).with(auth.bearer(organizer))).andExpect(status().isNoContent());
        assertThat(items(organizer).get(0).get("actorCount").asInt()).isEqualTo(4);

        // The second oldest blocks the recipient instead
        mockMvc.perform(post("/api/users/{u}/block", organizer.getUsername()).with(auth.bearer(runners.get(1)))).andExpect(status().isNoContent());
        assertThat(items(organizer).get(0).get("actorCount").asInt()).isEqualTo(3);

        mockMvc.perform(delete("/api/users/{u}/block", runners.get(0).getUsername()).with(auth.bearer(organizer))).andExpect(status().isNoContent());
        assertThat(items(organizer).get(0).get("actorCount").asInt()).isEqualTo(4);
    }

    @Test
    void aBlockedActorWhoActsLater_createsNothingAndDoesNotCount() throws Exception {
        UserAccount organizer = testData.createUser();
        UUID event = newEvent(organizer, 10);
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        UserAccount cris = testData.createUser();
        join(ana, event);
        awaitActorCount(organizer, 1);
        mockMvc.perform(post("/api/users/{u}/block", bea.getUsername()).with(auth.bearer(organizer))).andExpect(status().isNoContent());

        mockMvc.perform(post("/api/events/" + event + "/join").with(auth.bearer(bea)));
        join(cris, event);

        awaitActorCount(organizer, 2);
        assertThat(items(organizer).get(0).get("actorCount").asInt()).isEqualTo(2);
    }

    @Test
    void twoActionsAtTheSameTime_endInOneRowWithBothCounted() throws Exception {
        UserAccount organizer = testData.createUser();
        UserAccount other = testData.createUser();
        String event = UUID.randomUUID().toString();
        int actors = 12;
        List<UserAccount> users = new ArrayList<>();
        for (int i = 0; i < actors; i++) {
            users.add(testData.createUser());
        }

        ExecutorService pool = Executors.newFixedThreadPool(actors);
        try {
            List<Callable<List<Delivery>>> calls = new ArrayList<>();
            for (UserAccount user : users) {
                // Every one notifies the organizer and another recipient: batches share rows in the same order
                calls.add(() -> notificationService.create(joined(user, event), List.of(other.getId(), organizer.getId())));
            }
            for (Future<List<Delivery>> future : pool.invokeAll(calls)) {
                assertThat(future.get()).hasSize(2);
            }
        } finally {
            pool.shutdownNow();
        }

        for (UserAccount recipient : List.of(organizer, other)) {
            assertThat(jdbc.queryForObject("SELECT count(*) FROM notifications WHERE recipient_id = ?", Integer.class, recipient.getId())).isEqualTo(1);
            assertThat(jdbc.queryForObject("SELECT actor_count FROM notifications WHERE recipient_id = ?", Integer.class, recipient.getId())).isEqualTo(actors);
            assertThat(jdbc.queryForObject("SELECT jsonb_array_length(payload->'recentActorIds') FROM notifications WHERE recipient_id = ?",
                    Integer.class, recipient.getId())).isEqualTo(3);
        }
    }

    @Test
    void otherTypes_stayOneByOne() {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        UserAccount carol = testData.createUser();
        String group = UUID.randomUUID().toString();

        for (UserAccount actor : List.of(ana, bea)) {
            notificationService.create(new NewNotification(NotificationType.ADDED_TO_GROUP, actor.getId(),
                    NotificationTargetType.CONVERSATION, group, Map.of()), List.of(carol.getId()));
        }

        assertThat(jdbc.queryForObject("SELECT count(*) FROM notifications WHERE recipient_id = ?", Integer.class, carol.getId())).isEqualTo(2);
        assertThat(notificationService.list(carol.getId(), null, 10).items()).allSatisfy(n -> assertThat(n.actorCount()).isEqualTo(1));
    }

    // ---- helpers ----

    private static NewNotification joined(UserAccount actor, String event) {
        return new NewNotification(NotificationType.EVENT_JOINED, actor.getId(), NotificationTargetType.EVENT, event,
                Map.of("title", "Quedada", "waitlisted", false));
    }

    private UUID newEvent(UserAccount organizer, Integer capacity) {
        return eventService.create(io.github.yagogefaell.asaltamontes.support.TestDataFactory.publishable(new CreateEventDto(testData.uniqueName("Quedada"), null, EventType.MEETUP,
                Instant.now().plus(3, ChronoUnit.DAYS), null, "Asia/Tokyo", "Parking", null, null, "Tokio", null, null, capacity, EventVisibility.PUBLIC, null)), organizer).id();
    }

    private final java.util.Set<Long> seasoned = new java.util.HashSet<>();

    /**
     * T87a: someone joining her first event also brings EVENT_FIRST_TIMER to the organizer (EventFirstTimeIT). These
     * tests are about the other notifications, so every runner has been to one before: her own, already started.
     */
    private void join(UserAccount user, UUID event) throws Exception {
        if (seasoned.add(user.getId())) {
            UUID past = newEvent(user, null);
            jdbc.update("UPDATE events SET starts_at = now() - interval '2 days', ends_at = NULL, duration_min = NULL WHERE public_id = ?", past);
        }
        mockMvc.perform(post("/api/events/" + event + "/join").with(auth.bearer(user))).andExpect(status().isOk());
    }

    private JsonNode getJson(UserAccount user, String url) throws Exception {
        return objectMapper.readTree(mockMvc.perform(get(url).with(auth.bearer(user))).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
    }

    private List<JsonNode> items(UserAccount user) throws Exception {
        List<JsonNode> items = new ArrayList<>();
        getJson(user, "/api/notifications?limit=50").get("items").forEach(items::add);
        return items;
    }

    /** Notifications are made asynchronously after the commit: wait until the recipient's rows add up to {@code expected} actions. */
    private void awaitActorCount(UserAccount user, int expected) {
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertThat(jdbc.queryForObject(
                "SELECT coalesce(sum(actor_count), 0) FROM notifications WHERE recipient_id = ?", Integer.class, user.getId()))
                .isEqualTo(expected));
    }
}
