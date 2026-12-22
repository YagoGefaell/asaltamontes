package io.github.yagogefaell.asaltamontes.notification.domain;

/**
 * Kinds of notification. A later task (T19, T21, T23) adds its value here, its case in
 * {@code NotificationListener} and its text in the frontend; nothing else.
 */
public enum NotificationType {
    NEW_FOLLOWER,
    EVENT_JOINED,
    EVENT_UPDATED,
    EVENT_CANCELLED,
    WAITLIST_PROMOTED,
    EVENT_REMINDER,
    ADDED_TO_GROUP,
    COMMUNITY_JOIN_REQUEST,
    COMMUNITY_JOIN_APPROVED,
    COMMUNITY_JOIN_REJECTED,
    POST_COMMENT,
    FOLLOW_REQUEST,
    FOLLOW_REQUEST_APPROVED,
    // T55e (D-050): likes on her post or on her comment, grouped while unread
    POST_LIKED,
    COMMENT_LIKED,
    // T57b (D-052.8): her published event lacked a real meeting point and went back to draft
    EVENT_MOVED_TO_DRAFT,
    // T59d (V-3): her community published an event in its name. One unread per community: the newest replaces it
    COMMUNITY_EVENT_PUBLISHED,
    // T79a (D-063): the event she was going to is over: «¿Fuiste?»
    EVENT_DID_YOU_GO,
    // T66: the community she was in was merged into another one, which she is now in («X ahora es Y»)
    COMMUNITY_MERGED,
    // T87a (D-067.1): to the organizer and the host, «X viene por primera vez»; grouped per event while unread
    EVENT_FIRST_TIMER,
    // T87a: to the organizer, the host left her event, which has none now
    EVENT_HOST_LEFT,
    // T80c (D-065.4b): several occurrences of her series in a row without confirming she went: «¿Sigues en la serie?»
    EVENT_SERIES_STILL_IN,
    // T130a (D-083): a stranger sent her a message request, «X quiere hablarte». One per request, not per message
    MESSAGE_REQUEST;

    /**
     * T40c: while unread, one row per (recipient, type, target) that counts the people who did it. The list must match
     * the predicate of {@code uk_notifications_group_unread} and the {@code ON CONFLICT} of the service. T117: a group she
     * read today opens again when someone new does the same, so it is one row per day, not one per visit to the bell.
     */
    public boolean isGrouped() {
        return this == EVENT_JOINED || this == POST_COMMENT || this == COMMUNITY_JOIN_REQUEST || this == NEW_FOLLOWER
                || this == POST_LIKED || this == COMMENT_LIKED || this == EVENT_FIRST_TIMER;
    }
}
