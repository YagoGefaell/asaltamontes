package io.github.yagogefaell.asaltamontes.push.service;

import java.time.Duration;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Component;

import io.github.yagogefaell.asaltamontes.common.i18n.ServerMessages;
import io.github.yagogefaell.asaltamontes.notification.domain.NotificationTargetType;
import io.github.yagogefaell.asaltamontes.notification.domain.NotificationType;
import io.github.yagogefaell.asaltamontes.notification.dto.ActorDto;
import io.github.yagogefaell.asaltamontes.notification.dto.NotificationDto;
import io.github.yagogefaell.asaltamontes.push.service.PushMessage.Urgency;

/**
 * The text and the destination of each push. The lock screen shows little: the name of the person or of the chat, and a
 * short line. Routes only carry public ids, slugs and usernames (D-021) and match what the app does when she taps a
 * notification in the list ({@code notificationDestination}); a chat opens with {@code /messages?conversation=<id>}.
 * The texts are {@code push.*} in {@code messages*.properties}, in the language saved by the recipient (T131c); without a
 * locale, Spanish.
 */
@Component
public class PushContentFactory {

    static final int MAX_TITLE = 80;
    static final int MAX_BODY = 120;
    private static final String APP_NAME = "Asaltamontes";
    static final String HIDDEN_PREVIEW = "Mensaje nuevo";
    private static final Locale SPANISH = ServerMessages.DEFAULT;
    private static final Duration DEFAULT_TTL = Duration.ofHours(4);
    private static final Duration REMINDER_TTL = Duration.ofHours(2);
    /** The id of the «Esta semana no puedo» button, known to {@code push-sw.js}. */
    static final String SKIP_WEEK_ACTION = "skip-week";

    /** {@code groupName} is null in a private chat, where the title is the person. */
    public PushMessage forChatMessage(UUID conversationId, String groupName, String senderName, String content) {
        return forChatMessage(conversationId, groupName, senderName, content, true, SPANISH);
    }

    public PushMessage forChatMessage(UUID conversationId, String groupName, String senderName, String content,
                                      boolean showPreview) {
        return forChatMessage(conversationId, groupName, senderName, content, showPreview, SPANISH);
    }

    /**
     * {@code showPreview} false (her setting, T42d): the text never reaches the push service; the notification only
     * says there is a new message (in a group, from whom, since the title is the group).
     */
    public PushMessage forChatMessage(UUID conversationId, String groupName, String senderName, String content,
                                      boolean showPreview, Locale locale) {
        String preview = showPreview ? shorten(content, MAX_BODY) : t(locale, "push.chat.hidden");
        boolean group = groupName != null;
        String title = shorten(group ? (groupName.isBlank() ? t(locale, "push.group") : groupName) : senderName, MAX_TITLE);
        String body = group ? shorten(senderName + ": " + preview, MAX_BODY) : preview;
        return new PushMessage(title, body, "/messages?conversation=" + conversationId, "chat:" + conversationId,
                "message", null, Urgency.HIGH, DEFAULT_TTL);
    }

    public PushMessage forNotification(NotificationDto n) {
        return forNotification(n, true, SPANISH);
    }

    public PushMessage forNotification(NotificationDto n, boolean showPreview) {
        return forNotification(n, showPreview, SPANISH);
    }

    /**
     * {@code showPreview} false (her setting, global since D-044): like the chat, the lock screen still says who, but
     * nothing written by users reaches the push service: no event title, group name or community name.
     */
    public PushMessage forNotification(NotificationDto n, boolean showPreview, Locale locale) {
        Map<String, Object> payload = n.payload() == null ? Map.of() : n.payload();
        String who = who(n.actor(), n.actorCount(), locale);
        boolean plural = n.actorCount() > 1;
        String title = APP_NAME;
        String body = t(locale, "push.default");
        Urgency urgency = Urgency.NORMAL;
        Duration ttl = DEFAULT_TTL;
        String eventTitle = showPreview ? text(payload.get("title"), t(locale, "push.event.fallback")) : t(locale, "push.event.hidden");
        String community = showPreview ? text(payload.get("communityName"), t(locale, "push.community.fallback"))
                : t(locale, "push.community.hidden");
        String joinedEvent = showPreview ? t(locale, "push.event.quoted", eventTitle) : t(locale, "push.event.yours");
        String count = plural ? "other" : "one";

        switch (n.type()) {
            case NEW_FOLLOWER -> {
                title = who;
                body = t(locale, "push.newFollower." + count);
            }
            case FOLLOW_REQUEST -> {
                title = who;
                body = t(locale, "push.followRequest");
            }
            case FOLLOW_REQUEST_APPROVED -> {
                title = who;
                body = t(locale, "push.followApproved");
            }
            case EVENT_JOINED -> {
                title = who;
                body = Boolean.TRUE.equals(payload.get("waitlisted"))
                        ? t(locale, "push.eventJoined.waitlist", joinedEvent)
                        : t(locale, "push.eventJoined." + count, joinedEvent);
            }
            case EVENT_UPDATED -> {
                title = eventTitle;
                body = t(locale, "push.eventUpdated");
            }
            case EVENT_CANCELLED -> {
                title = eventTitle;
                body = t(locale, "push.eventCancelled");
                urgency = Urgency.HIGH;
            }
            case COMMUNITY_EVENT_PUBLISHED -> {
                title = community;
                // T75: her own event in the community is hers, not the community's (no «hosted» payload = signed, as before)
                boolean signed = !Boolean.FALSE.equals(payload.get("hosted"));
                body = signed
                        ? (showPreview ? t(locale, "push.communityEvent", eventTitle) : t(locale, "push.communityEvent.hidden"))
                        : (showPreview ? t(locale, "push.communityEvent.hosted", who, joinedEvent)
                                : t(locale, "push.communityEvent.hostedHidden", who));
            }
            case EVENT_MOVED_TO_DRAFT -> {
                title = eventTitle;
                body = t(locale, "push.eventDraft");
            }
            case WAITLIST_PROMOTED -> {
                title = eventTitle;
                body = t(locale, "push.waitlistPromoted");
                urgency = Urgency.HIGH;
            }
            case EVENT_REMINDER -> {
                title = eventTitle;
                Object hours = payload.get("hoursBefore");
                body = hours instanceof Number h ? t(locale, "push.reminder.hours", String.valueOf(h.intValue()))
                        : t(locale, "push.reminder.soon");
                urgency = Urgency.HIGH;
                ttl = REMINDER_TTL;
            }
            // T80c (D-065.4b): she answers in the occurrence it opens
            case EVENT_SERIES_STILL_IN -> {
                title = eventTitle;
                body = t(locale, "push.seriesStillIn");
            }
            // T87a (D-067.1): to the organizer and the host
            case EVENT_FIRST_TIMER -> {
                title = who;
                body = t(locale, "push.firstTimer." + count, joinedEvent);
            }
            case EVENT_HOST_LEFT -> {
                title = eventTitle;
                body = t(locale, "push.hostLeft");
            }
            case EVENT_DID_YOU_GO -> {
                title = eventTitle;
                body = t(locale, "push.didYouGo");
            }
            case ADDED_TO_GROUP -> {
                title = showPreview ? text(payload.get("groupName"), t(locale, "push.group")) : t(locale, "push.group");
                body = t(locale, "push.addedToGroup", who);
            }
            // T130a (D-083): the message itself stays off the lock screen, as with any stranger's
            case MESSAGE_REQUEST -> {
                title = who;
                body = t(locale, "push.messageRequest");
            }
            case COMMUNITY_JOIN_REQUEST -> {
                title = community;
                body = t(locale, "push.joinRequest." + count, who);
            }
            case COMMUNITY_JOIN_APPROVED -> {
                title = community;
                body = t(locale, "push.joinApproved");
            }
            case COMMUNITY_JOIN_REJECTED -> {
                title = community;
                body = t(locale, "push.joinRejected");
            }
            // T66: names written by users stay off the lock screen without the preview
            case COMMUNITY_MERGED -> {
                title = community;
                body = showPreview
                        ? t(locale, "push.merged", text(payload.get("fromName"), t(locale, "push.merged.fromFallback")), community)
                        : t(locale, "push.merged.hidden");
            }
            case POST_COMMENT -> {
                title = who;
                body = t(locale, "push.postComment." + count);
            }
            // T55e (D-050): «A ana y 4 más les gusta…»; the name goes in the title, as in the other grouped ones
            case POST_LIKED -> {
                title = who;
                body = t(locale, "push.postLiked." + count);
            }
            case COMMENT_LIKED -> {
                title = who;
                body = t(locale, "push.commentLiked." + count);
            }
        }
        String ref = n.target() == null ? null : n.target().ref();
        PushMessage message = new PushMessage(shorten(title, MAX_TITLE), shorten(body, MAX_BODY), route(n),
                "n:" + n.type() + ":" + ref, "notification", n.type().name(), urgency, ttl);
        // T80c (D-065.4a): the button opens the occurrence and leaves it (the service worker marks that it came from here)
        if (skipsWeek(n) && n.target().type() == NotificationTargetType.EVENT && n.target().ref() != null) {
            message = message.withAction(new PushMessage.Action(SKIP_WEEK_ACTION, t(locale, "push.skipWeek"),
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

    private static String who(ActorDto actor, int count, Locale locale) {
        if (actor == null) {
            return t(locale, "push.someone");
        }
        String name = actor.fullName() == null || actor.fullName().isBlank() ? actor.username() : actor.fullName();
        return count > 1 ? t(locale, "push.who.many", name, String.valueOf(count - 1)) : name;
    }

    /** Names and titles go in as arguments, never as the pattern: what users write is not parsed. */
    private static String t(Locale locale, String key, Object... args) {
        return ServerMessages.get(locale, key, args);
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
}
