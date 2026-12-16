package io.github.yagogefaell.asaltamontes.push.service;

import java.time.Duration;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Component;

import io.github.yagogefaell.asaltamontes.notification.domain.NotificationTargetType;
import io.github.yagogefaell.asaltamontes.event.domain.EventNoticeTemplate;
import io.github.yagogefaell.asaltamontes.notification.domain.NotificationType;
import io.github.yagogefaell.asaltamontes.notification.dto.ActorDto;
import io.github.yagogefaell.asaltamontes.notification.dto.NotificationDto;
import io.github.yagogefaell.asaltamontes.push.service.PushMessage.Urgency;

/**
 * The text and the destination of each push. The lock screen shows little: the name of the person or of the chat, and a
 * short line. Routes only carry public ids, slugs and usernames (D-021) and match what the app does when she taps a
 * notification in the list ({@code notificationDestination}); a chat opens with {@code /messages?conversation=<id>}.
 */
@Component
public class PushContentFactory {

    static final int MAX_TITLE = 80;
    static final int MAX_BODY = 120;
    private static final String APP_NAME = "Asaltamontes";
    static final String HIDDEN_PREVIEW = "Mensaje nuevo";
    private static final Duration DEFAULT_TTL = Duration.ofHours(4);
    private static final Duration REMINDER_TTL = Duration.ofHours(2);
    /** The id of the «Esta semana no puedo» button, known to {@code push-sw.js}. */
    static final String SKIP_WEEK_ACTION = "skip-week";

    /** {@code groupName} is null in a private chat, where the title is the person. */
    public PushMessage forChatMessage(UUID conversationId, String groupName, String senderName, String content) {
        return forChatMessage(conversationId, groupName, senderName, content, true);
    }

    /**
     * {@code showPreview} false (her setting, T42d): the text never reaches the push service; the notification only
     * says there is a new message (in a group, from whom, since the title is the group).
     */
    public PushMessage forChatMessage(UUID conversationId, String groupName, String senderName, String content,
                                      boolean showPreview) {
        String preview = showPreview ? shorten(content, MAX_BODY) : HIDDEN_PREVIEW;
        boolean group = groupName != null;
        String title = shorten(group ? (groupName.isBlank() ? "Grupo" : groupName) : senderName, MAX_TITLE);
        String body = group ? shorten(senderName + ": " + preview, MAX_BODY) : preview;
        return new PushMessage(title, body, "/messages?conversation=" + conversationId, "chat:" + conversationId,
                "message", null, Urgency.HIGH, DEFAULT_TTL);
    }

    public PushMessage forNotification(NotificationDto n) {
        return forNotification(n, true);
    }

    /**
     * {@code showPreview} false (her setting, global since D-044): like the chat, the lock screen still says who, but
     * nothing written by users reaches the push service: no event title, group name or community name.
     */
    public PushMessage forNotification(NotificationDto n, boolean showPreview) {
        Map<String, Object> payload = n.payload() == null ? Map.of() : n.payload();
        String who = who(n.actor(), n.actorCount());
        boolean plural = n.actorCount() > 1;
        String title = APP_NAME;
        String body = "Tienes una notificación nueva";
        Urgency urgency = Urgency.NORMAL;
        Duration ttl = DEFAULT_TTL;
        String eventTitle = showPreview ? text(payload.get("title"), "la quedada") : "Quedada";
        String community = showPreview ? text(payload.get("communityName"), "tu comunidad") : "Comunidad";
        String joinedEvent = showPreview ? "«" + eventTitle + "»" : "tu quedada";

        switch (n.type()) {
            case NEW_FOLLOWER -> {
                title = who;
                body = plural ? "han empezado a seguirte" : "ha empezado a seguirte";
            }
            case FOLLOW_REQUEST -> {
                title = who;
                body = "quiere seguirte";
            }
            case FOLLOW_REQUEST_APPROVED -> {
                title = who;
                body = "ha aceptado tu solicitud de seguimiento";
            }
            case EVENT_JOINED -> {
                title = who;
                body = Boolean.TRUE.equals(payload.get("waitlisted"))
                        ? "se ha apuntado a la lista de espera de " + joinedEvent
                        : (plural ? "se han apuntado a " : "se ha apuntado a ") + joinedEvent;
            }
            case EVENT_UPDATED -> {
                title = eventTitle;
                body = "La quedada se ha actualizado";
            }
            case EVENT_CANCELLED -> {
                title = eventTitle;
                body = "La quedada se ha cancelado";
                urgency = Urgency.HIGH;
            }
            case COMMUNITY_EVENT_PUBLISHED -> {
                title = community;
                // T75: her own event in the community is hers, not the community's (no «hosted» payload = signed, as before)
                boolean signed = !Boolean.FALSE.equals(payload.get("hosted"));
                body = signed
                        ? (showPreview ? "Nueva quedada: " + eventTitle : "Nueva quedada en tu comunidad")
                        : who + (showPreview ? " ha publicado " + joinedEvent : " ha publicado una quedada");
            }
            // T88: the template's text and, with the preview on, the line she wrote
            case EVENT_NOTICE -> {
                title = eventTitle;
                body = noticeLabel(payload.get("template"));
                if (showPreview && payload.get("note") instanceof String note && !note.isBlank()) {
                    body = body + ": " + note;
                }
                urgency = Urgency.HIGH;
            }
            case EVENT_MOVED_TO_DRAFT -> {
                title = eventTitle;
                body = "Ha vuelto a borrador: añade lo que falta para publicarla";
            }
            case WAITLIST_PROMOTED -> {
                title = eventTitle;
                body = "¡Tienes plaza!";
                urgency = Urgency.HIGH;
            }
            case EVENT_REMINDER -> {
                title = eventTitle;
                Object hours = payload.get("hoursBefore");
                body = hours instanceof Number h ? "Empieza en " + h.intValue() + " h" : "Empieza pronto";
                urgency = Urgency.HIGH;
                ttl = REMINDER_TTL;
            }
            // T80c (D-065.4b): she answers in the occurrence it opens
            case EVENT_SERIES_STILL_IN -> {
                title = eventTitle;
                body = "¿Sigues en esta serie?";
            }
            // T87a (D-067.1): to the organizer and the host
            case EVENT_FIRST_TIMER -> {
                title = who;
                body = (plural ? "vienen por primera vez a " : "viene por primera vez a ") + joinedEvent;
            }
            case EVENT_HOST_LEFT -> {
                title = eventTitle;
                body = "La anfitriona se ha desapuntado: elige otra";
            }
            case EVENT_DID_YOU_GO -> {
                title = eventTitle;
                body = "¿Fuiste? Cuéntanos si estuviste";
            }
            case ADDED_TO_GROUP -> {
                title = showPreview ? text(payload.get("groupName"), "Grupo") : "Grupo";
                body = who + " te ha añadido al grupo";
            }
            case COMMUNITY_JOIN_REQUEST -> {
                title = community;
                body = who + (plural ? " quieren unirse" : " quiere unirse");
            }
            case COMMUNITY_JOIN_APPROVED -> {
                title = community;
                body = "Tu solicitud ha sido aceptada";
            }
            case COMMUNITY_JOIN_REJECTED -> {
                title = community;
                body = "Tu solicitud no ha sido aceptada";
            }
            // T66: names written by users stay off the lock screen without the preview
            case COMMUNITY_MERGED -> {
                title = community;
                body = showPreview ? "«" + text(payload.get("fromName"), "Tu comunidad") + "» ahora es «" + community + "»"
                        : "Tu comunidad se ha unido a otra";
            }
            case POST_COMMENT -> {
                title = who;
                body = plural ? "han comentado tu publicación" : "ha comentado tu publicación";
            }
            // T55e (D-050): «A ana y 4 más les gusta…»; the name goes in the title, as in the other grouped ones
            case POST_LIKED -> {
                title = who;
                body = plural ? "les gusta tu publicación" : "le gusta tu publicación";
            }
            case COMMENT_LIKED -> {
                title = who;
                body = plural ? "les gusta tu comentario" : "le gusta tu comentario";
            }
        }
        String ref = n.target() == null ? null : n.target().ref();
        PushMessage message = new PushMessage(shorten(title, MAX_TITLE), shorten(body, MAX_BODY), route(n),
                "n:" + n.type() + ":" + ref, "notification", n.type().name(), urgency, ttl);
        // T80c (D-065.4a): the button opens the occurrence and leaves it (the service worker marks that it came from here)
        if (skipsWeek(n) && n.target().type() == NotificationTargetType.EVENT && n.target().ref() != null) {
            message = message.withAction(new PushMessage.Action(SKIP_WEEK_ACTION, "Esta semana no puedo",
                    "/events/" + encode(n.target().ref()) + "?week=skip"));
        }
        return message;
    }

    /** The 24 h reminder of an occurrence of a series she can leave (T80c). */
    private static boolean skipsWeek(NotificationDto n) {
        return n.type() == NotificationType.EVENT_REMINDER && n.payload() != null
                && Boolean.TRUE.equals(n.payload().get("skipWeek")) && n.target() != null;
    }

    /** Mirrors {@code notificationDestination} of the frontend; always an in-app path. */
    static String route(NotificationDto n) {
        if (n.type() == NotificationType.NEW_FOLLOWER) {
            return n.actorCount() > 1 || n.actor() == null ? "/me/followers" : "/users/" + encode(n.actor().username());
        }
        if (n.target() == null || n.target().ref() == null || n.target().type() == null) {
            return "/notifications";
        }
        String ref = encode(n.target().ref());
        return switch (n.target().type()) {
            // T80c: without buttons (Safari on iPhone) the tap opens it with «Esta semana no puedo» at hand
            case EVENT -> "/events/" + ref + (skipsWeek(n) ? "?week=ask" : "");
            case COMMUNITY -> n.type() == NotificationType.COMMUNITY_JOIN_REQUEST
                    ? "/communities/" + ref + "/settings/requests" : "/communities/" + ref;
            case POST -> n.type() == NotificationType.POST_LIKED ? "/posts/" + ref : "/posts/" + ref + "?comments=1";
            // T55e: a liked comment opens its post with the comments; the post is in the payload
            case COMMENT -> n.payload() != null && n.payload().get("postId") instanceof String post && !post.isBlank()
                    ? "/posts/" + encode(post) + "?comments=1" : "/notifications";
            case USER -> n.type() == NotificationType.FOLLOW_REQUEST ? "/notifications/requests" : "/users/" + ref;
            case CONVERSATION -> "/messages?conversation=" + ref;
        };
    }

    private static String who(ActorDto actor, int count) {
        if (actor == null) {
            return "Alguien";
        }
        String name = actor.fullName() == null || actor.fullName().isBlank() ? actor.username() : actor.fullName();
        return count > 1 ? name + " y " + (count - 1) + " más" : name;
    }

    private static String text(Object value, String fallback) {
        return value instanceof String s && !s.isBlank() ? s : fallback;
    }

    private static String encode(String segment) {
        return java.net.URLEncoder.encode(segment, java.nio.charset.StandardCharsets.UTF_8).replace("+", "%20");
    }

    /** One line, no more than {@code max} characters. */
    static String shorten(String value, int max) {
        if (value == null) {
            return "";
        }
        String line = value.replaceAll("\\s+", " ").trim();
        if (line.length() <= max) {
            return line;
        }
        int end = max - 1;
        // Do not cut a surrogate pair in half
        if (Character.isHighSurrogate(line.charAt(end - 1))) {
            end--;
        }
        return line.substring(0, end).trim() + "…";
    }

    private static String noticeLabel(Object template) {
        if (template instanceof String name) {
            for (EventNoticeTemplate t : EventNoticeTemplate.values()) {
                if (t.name().equals(name)) {
                    return t.label();
                }
            }
        }
        return "Aviso de la organizadora";
    }
}
