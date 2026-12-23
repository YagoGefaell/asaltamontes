package io.github.yagogefaell.asaltamontes.push;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import io.github.yagogefaell.asaltamontes.notification.domain.NotificationTargetType;
import io.github.yagogefaell.asaltamontes.notification.domain.NotificationType;
import io.github.yagogefaell.asaltamontes.notification.dto.ActorDto;
import io.github.yagogefaell.asaltamontes.notification.dto.NotificationDto;
import io.github.yagogefaell.asaltamontes.notification.dto.TargetDto;
import io.github.yagogefaell.asaltamontes.push.service.PushContentFactory;
import io.github.yagogefaell.asaltamontes.push.service.PushMessage;
import io.github.yagogefaell.asaltamontes.push.service.PushMessage.Urgency;
import io.github.yagogefaell.asaltamontes.push.service.PushThrottle;

/** T42b: the text and route of each push, and the throttle of community chats. */
class PushContentFactoryTest {

    private final PushContentFactory factory = new PushContentFactory();
    private static final ActorDto ANA = new ActorDto("ana", "Ana García", null, false, false, false);

    private static NotificationDto notification(NotificationType type, ActorDto actor, int count, TargetDto target, Map<String, Object> payload) {
        return new NotificationDto(UUID.randomUUID(), type, actor, target, payload, count, actor == null ? List.of() : List.of(actor),
                null, Instant.now());
    }

    @Test
    void withTheStartOfTheMessageHidden_theTextIsNotInThePayloadAtAll() {
        UUID chat = UUID.randomUUID();

        PushMessage direct = factory.forChatMessage(chat, null, "Ana García", "secreto", false);
        PushMessage group = factory.forChatMessage(chat, "Trail", "Ana García", "secreto", false);

        assertThat(direct.body()).isEqualTo("Mensaje nuevo");
        assertThat(group.body()).isEqualTo("Ana García: Mensaje nuevo");
        assertThat(direct.toString() + group).doesNotContain("secreto");
        assertThat(direct.url()).isEqualTo("/messages?conversation=" + chat);
    }

    @Test
    void aPrivateChatTitlesWithThePerson_andAGroupWithItsName() {
        UUID chat = UUID.randomUUID();

        PushMessage direct = factory.forChatMessage(chat, null, "Ana García", "hola");
        PushMessage group = factory.forChatMessage(chat, "Trail del domingo", "Ana García", "hola");

        assertThat(direct.title()).isEqualTo("Ana García");
        assertThat(direct.body()).isEqualTo("hola");
        assertThat(group.title()).isEqualTo("Trail del domingo");
        assertThat(group.body()).isEqualTo("Ana García: hola");
        assertThat(direct.url()).isEqualTo("/messages?conversation=" + chat);
        assertThat(direct.tag()).isEqualTo("chat:" + chat);
        assertThat(direct.urgency()).isEqualTo(Urgency.HIGH);
    }

    @Test
    void textIsOneLineAndNeverCutInTheMiddleOfAnEmoji() {
        String emoji = "🏃";
        PushMessage push = factory.forChatMessage(UUID.randomUUID(), null, "Ana", ("a".repeat(118) + emoji + emoji));

        assertThat(push.body()).hasSizeLessThanOrEqualTo(120).endsWith("…");
        assertThat(push.body().chars().filter(c -> Character.isHighSurrogate((char) c)).count())
                .isEqualTo(push.body().chars().filter(c -> Character.isLowSurrogate((char) c)).count());
        assertThat(factory.forChatMessage(UUID.randomUUID(), null, "Ana", "uno\n\n  dos\ttres").body()).isEqualTo("uno dos tres");
    }

    @Test
    void everyNotificationTypeHasATextAndARouteWithoutInternalIds() {
        UUID ref = UUID.randomUUID();
        for (NotificationType type : NotificationType.values()) {
            TargetDto target = switch (type) {
                case NEW_FOLLOWER, FOLLOW_REQUEST, FOLLOW_REQUEST_APPROVED -> new TargetDto(NotificationTargetType.USER, "ana");
                case ADDED_TO_GROUP -> new TargetDto(NotificationTargetType.CONVERSATION, ref.toString());
                case COMMUNITY_JOIN_REQUEST, COMMUNITY_JOIN_APPROVED, COMMUNITY_JOIN_REJECTED -> new TargetDto(NotificationTargetType.COMMUNITY, "trail-madrid");
                case POST_COMMENT, POST_LIKED -> new TargetDto(NotificationTargetType.POST, ref.toString());
                case COMMENT_LIKED -> new TargetDto(NotificationTargetType.COMMENT, ref.toString());
                default -> new TargetDto(NotificationTargetType.EVENT, ref.toString());
            };
            PushMessage push = factory.forNotification(notification(type, ANA, 1, target,
                    Map.of("title", "Salida", "communityName", "Trail Madrid", "groupName", "Grupo", "hoursBefore", 24)));

            assertThat(push.title()).as(type.name()).isNotBlank();
            assertThat(push.body()).as(type.name()).isNotBlank().isNotEqualTo("Tienes una notificación nueva");
            assertThat(push.url()).as(type.name()).startsWith("/").doesNotContain(" ");
            assertThat(push.type()).isEqualTo(type.name());
            assertThat(push.kind()).isEqualTo("notification");
        }
    }

    @Test
    void theDayBeforeReminderOfAnOccurrence_hasTheThisWeekButton_andWithoutButtonsOpensItAtHand() {
        UUID ref = UUID.randomUUID();
        TargetDto target = new TargetDto(NotificationTargetType.EVENT, ref.toString());

        PushMessage skippable = factory.forNotification(notification(NotificationType.EVENT_REMINDER, null, 1, target,
                Map.of("title", "Martes", "hoursBefore", 24, "skipWeek", true)));
        PushMessage plain = factory.forNotification(notification(NotificationType.EVENT_REMINDER, null, 1, target,
                Map.of("title", "Martes", "hoursBefore", 24)));

        assertThat(skippable.url()).isEqualTo("/events/" + ref + "?week=ask");
        assertThat(skippable.action()).isEqualTo(new PushMessage.Action("skip-week", "Esta semana no puedo",
                "/events/" + ref + "?week=skip"));
        // The badge is added later and keeps the button
        assertThat(skippable.withBadge(2).action()).isEqualTo(skippable.action());
        assertThat(plain.url()).isEqualTo("/events/" + ref);
        assertThat(plain.action()).isNull();

        PushMessage stillIn = factory.forNotification(notification(NotificationType.EVENT_SERIES_STILL_IN, null, 1, target,
                Map.of("title", "Martes")));
        assertThat(stillIn.title()).isEqualTo("Martes");
        assertThat(stillIn.body()).isEqualTo("¿Sigues en esta serie?");
        assertThat(stillIn.url()).isEqualTo("/events/" + ref);
    }

    @Test
    void withThePreviewHidden_noNotificationCarriesTextWrittenByUsers_butStillSaysWho() {
        UUID ref = UUID.randomUUID();
        for (NotificationType type : NotificationType.values()) {
            TargetDto target = new TargetDto(NotificationTargetType.EVENT, ref.toString());
            Map<String, Object> payload = Map.of("title", "Ruta secreta", "communityName", "Club privado", "groupName", "Las del sábado",
                    "hoursBefore", 24, "waitlisted", true);
            PushMessage shown = factory.forNotification(notification(type, ANA, 1, target, payload), true);
            PushMessage hidden = factory.forNotification(notification(type, ANA, 1, target, payload), false);

            assertThat(hidden.title() + " " + hidden.body()).as(type.name())
                    .doesNotContain("Ruta secreta", "Club privado", "Las del sábado");
            assertThat(hidden.body()).as(type.name()).isNotBlank();
            assertThat(hidden.url()).isEqualTo(shown.url());
            assertThat(hidden.tag()).isEqualTo(shown.tag());
        }
        PushMessage follower = factory.forNotification(notification(NotificationType.NEW_FOLLOWER, ANA, 1,
                new TargetDto(NotificationTargetType.USER, "ana"), Map.of()), false);
        assertThat(follower.title()).isEqualTo(ANA.fullName());
    }

    @Test
    void routesFollowTheApp() {
        UUID ref = UUID.randomUUID();
        assertThat(factory.forNotification(notification(NotificationType.NEW_FOLLOWER, ANA, 1, new TargetDto(NotificationTargetType.USER, "me"), Map.of())).url())
                .isEqualTo("/users/ana");
        assertThat(factory.forNotification(notification(NotificationType.NEW_FOLLOWER, ANA, 3, new TargetDto(NotificationTargetType.USER, "me"), Map.of())).url())
                .isEqualTo("/me/followers");
        assertThat(factory.forNotification(notification(NotificationType.FOLLOW_REQUEST, ANA, 1, new TargetDto(NotificationTargetType.USER, "ana"), Map.of())).url())
                .isEqualTo("/notifications/requests");
        assertThat(factory.forNotification(notification(NotificationType.POST_COMMENT, ANA, 1, new TargetDto(NotificationTargetType.POST, ref.toString()), Map.of())).url())
                .isEqualTo("/posts/" + ref + "?comments=1");
        assertThat(factory.forNotification(notification(NotificationType.COMMUNITY_JOIN_REQUEST, ANA, 1, new TargetDto(NotificationTargetType.COMMUNITY, "trail"), Map.of())).url())
                .isEqualTo("/communities/trail/settings/requests");
        assertThat(factory.forNotification(notification(NotificationType.WAITLIST_PROMOTED, null, 1, null, Map.of())).url())
                .isEqualTo("/notifications");
        // A username with odd characters cannot break out of the path
        assertThat(factory.forNotification(notification(NotificationType.NEW_FOLLOWER, new ActorDto("a/../b?x", "A", null, false, false, false), 1, null, Map.of())).url())
                .isEqualTo("/users/a%2F..%2Fb%3Fx");
    }

    @Test
    void groupedNotificationsSayHowManyPeople() {
        PushMessage push = factory.forNotification(notification(NotificationType.POST_COMMENT, ANA, 3,
                new TargetDto(NotificationTargetType.POST, UUID.randomUUID().toString()), Map.of()));

        assertThat(push.title()).isEqualTo("Ana García y 2 más");
        assertThat(push.body()).isEqualTo("han comentado tu publicación");
    }

    @Test
    void theThrottleLetsOneThroughPerPersonAndConversationEveryFiveMinutes() {
        PushThrottle throttle = new PushThrottle();
        UUID chat = UUID.randomUUID();
        Instant t0 = Instant.parse("2026-11-17T10:00:00Z");

        assertThat(throttle.tryAcquire(1L, chat, t0)).isTrue();
        assertThat(throttle.tryAcquire(1L, chat, t0.plusSeconds(60))).isFalse();
        assertThat(throttle.tryAcquire(1L, chat, t0.plusSeconds(299))).isFalse();
        // Another person, another chat
        assertThat(throttle.tryAcquire(2L, chat, t0.plusSeconds(60))).isTrue();
        assertThat(throttle.tryAcquire(1L, UUID.randomUUID(), t0.plusSeconds(60))).isTrue();
        // A refused one does not extend the wait
        assertThat(throttle.tryAcquire(1L, chat, t0.plusSeconds(300))).isTrue();
    }

    @Test
    void likes_sayWhoLikesThePostOrTheComment_andOpenThePostOrItsComments() {
        UUID post = UUID.randomUUID();
        UUID comment = UUID.randomUUID();

        PushMessage onPost = factory.forNotification(notification(NotificationType.POST_LIKED, ANA, 3,
                new TargetDto(NotificationTargetType.POST, post.toString()), Map.of()), true);
        PushMessage onComment = factory.forNotification(notification(NotificationType.COMMENT_LIKED, ANA, 1,
                new TargetDto(NotificationTargetType.COMMENT, comment.toString()), Map.of("postId", post.toString())), true);

        assertThat(onPost.title()).isEqualTo("Ana García y 2 más");
        assertThat(onPost.body()).isEqualTo("les gusta tu publicación");
        assertThat(onPost.url()).isEqualTo("/posts/" + post);
        assertThat(onComment.body()).isEqualTo("le gusta tu comentario");
        assertThat(onComment.url()).isEqualTo("/posts/" + post + "?comments=1");
        assertThat(onComment.tag()).isEqualTo("n:COMMENT_LIKED:" + comment);
    }

    @Test
    void likePushes_atMostOnceAnHourPerUserAndTarget() {
        PushThrottle throttle = new PushThrottle();
        Instant now = Instant.parse("2026-11-20T10:00:00Z");

        assertThat(throttle.tryAcquireLike(1L, "POST_LIKED:p1", now)).isTrue();
        assertThat(throttle.tryAcquireLike(1L, "POST_LIKED:p1", now.plusSeconds(59 * 60))).isFalse();
        assertThat(throttle.tryAcquireLike(1L, "POST_LIKED:p2", now.plusSeconds(60))).isTrue();
        assertThat(throttle.tryAcquireLike(2L, "POST_LIKED:p1", now.plusSeconds(60))).isTrue();
        assertThat(throttle.tryAcquireLike(1L, "POST_LIKED:p1", now.plusSeconds(60 * 60))).isTrue();
    }

    /** T131c: in the language she saved; the routes and what users wrote do not change. */
    @Test
    void inEnglish_theTextsAreInEnglish() {
        Locale en = Locale.forLanguageTag("en");
        UUID chat = UUID.randomUUID();
        TargetDto event = new TargetDto(NotificationTargetType.EVENT, UUID.randomUUID().toString());

        assertThat(factory.forChatMessage(chat, null, "Ana García", "secreto", false, en).body()).isEqualTo("New message");
        assertThat(factory.forChatMessage(chat, "", "Ana García", "hola", true, en).title()).isEqualTo("Group");
        PushMessage joined = factory.forNotification(notification(NotificationType.EVENT_JOINED, ANA, 3, event,
                Map.of("title", "Trail del domingo")), true, en);
        assertThat(joined.title()).isEqualTo("Ana García and 2 more");
        assertThat(joined.body()).isEqualTo("joined «Trail del domingo»");
        PushMessage reminder = factory.forNotification(notification(NotificationType.EVENT_REMINDER, null, 1, event,
                Map.of("title", "Trail", "hoursBefore", 24, "skipWeek", true)), true, en);
        assertThat(reminder.body()).isEqualTo("Starts in 24 h");
        assertThat(reminder.action().title()).isEqualTo("Can't make it this week");
        assertThat(factory.forNotification(notification(NotificationType.EVENT_CANCELLED, null, 1, event, Map.of()), false, en).title())
                .isEqualTo("Event");
        assertThat(factory.forNotification(notification(NotificationType.NEW_FOLLOWER, null, 1, null, Map.of()), true, en).title())
                .isEqualTo("Someone");
        // Every type has an English text of its own, not the Spanish one
        for (NotificationType type : NotificationType.values()) {
            PushMessage es = factory.forNotification(notification(type, ANA, 1, event, Map.of()), false);
            PushMessage english = factory.forNotification(notification(type, ANA, 1, event, Map.of()), false, en);
            assertThat(english.url()).as(type.name()).isEqualTo(es.url());
            assertThat(english.title() + " " + english.body()).as(type.name()).isNotEqualTo(es.title() + " " + es.body());
        }
    }
}
