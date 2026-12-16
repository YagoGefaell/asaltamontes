package io.github.yagogefaell.asaltamontes.notification.service;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import io.github.yagogefaell.asaltamontes.community.service.CommunitiesMerged;
import io.github.yagogefaell.asaltamontes.community.service.JoinRequestDecided;
import io.github.yagogefaell.asaltamontes.community.service.JoinRequested;
import io.github.yagogefaell.asaltamontes.event.domain.AttendeeStatus;
import io.github.yagogefaell.asaltamontes.event.service.AttendeePromoted;
import io.github.yagogefaell.asaltamontes.event.service.CommunityEventPublished;
import io.github.yagogefaell.asaltamontes.event.service.EventAttendeeJoined;
import io.github.yagogefaell.asaltamontes.event.service.EventCancelled;
import io.github.yagogefaell.asaltamontes.event.service.EventCelebrated;
import io.github.yagogefaell.asaltamontes.event.service.EventHostLeft;
import io.github.yagogefaell.asaltamontes.event.service.FirstTimerJoined;
import io.github.yagogefaell.asaltamontes.event.service.EventNotificationSource;
import io.github.yagogefaell.asaltamontes.event.service.EventReminder;
import io.github.yagogefaell.asaltamontes.event.service.SeriesStillInAsked;
import io.github.yagogefaell.asaltamontes.event.service.EventSeriesCancelled;
import io.github.yagogefaell.asaltamontes.event.service.EventSeriesUpdated;
import io.github.yagogefaell.asaltamontes.event.service.EventNotificationSource.EventInfo;
import io.github.yagogefaell.asaltamontes.event.service.EventUpdated;
import io.github.yagogefaell.asaltamontes.event.service.EventNoticeSent;
import io.github.yagogefaell.asaltamontes.infrastructure.config.AsyncConfig;
import io.github.yagogefaell.asaltamontes.message.service.AddedToGroup;
import io.github.yagogefaell.asaltamontes.notification.domain.NotificationTargetType;
import io.github.yagogefaell.asaltamontes.notification.domain.NotificationType;
import io.github.yagogefaell.asaltamontes.notification.service.NotificationService.Delivery;
import io.github.yagogefaell.asaltamontes.notification.service.NotificationService.NewNotification;
import io.github.yagogefaell.asaltamontes.post.service.CommentLiked;
import io.github.yagogefaell.asaltamontes.post.service.PostCommented;
import io.github.yagogefaell.asaltamontes.post.service.PostLiked;
import io.github.yagogefaell.asaltamontes.user.repository.UserAccountRepository;
import io.github.yagogefaell.asaltamontes.user.service.FollowRequestApproved;
import io.github.yagogefaell.asaltamontes.user.service.FollowRequested;
import io.github.yagogefaell.asaltamontes.user.service.UserFollowed;

/**
 * Turns domain events into notifications (T18). It runs after the commit of the action that published the event, on
 * its own thread pool: a failure here is logged and never reaches the action (following still answers 204).
 * Adding a notification type means one more method here (and its value in {@link NotificationType}).
 *
 * <p>The actor never notifies herself and blocks (T13) are honoured: both are enforced in
 * {@link NotificationService#create}.
 */
@Component
public class NotificationListener {

    private static final Logger log = LoggerFactory.getLogger(NotificationListener.class);

    // Told when the event changes or is cancelled. T62a: «Puede que sí» too, she may still go
    private static final Set<AttendeeStatus> ACTIVE = Set.of(AttendeeStatus.GOING, AttendeeStatus.WAITLIST, AttendeeStatus.MAYBE);

    /** Who gets the reminder N hours before (T62a): «Puede que sí» only the one of the day before. */
    static Set<AttendeeStatus> reminderAudience(int hoursBefore) {
        return hoursBefore >= 24 ? Set.of(AttendeeStatus.GOING, AttendeeStatus.MAYBE) : Set.of(AttendeeStatus.GOING);
    }

    private final NotificationService notificationService;
    private final EventNotificationSource eventSource;
    private final UserAccountRepository userAccountRepository;
    private final SimpMessagingTemplate messagingTemplate;
    private final ApplicationEventPublisher eventPublisher;

    public NotificationListener(NotificationService notificationService, EventNotificationSource eventSource,
                                UserAccountRepository userAccountRepository, SimpMessagingTemplate messagingTemplate,
                                ApplicationEventPublisher eventPublisher) {
        this.notificationService = notificationService;
        this.eventSource = eventSource;
        this.userAccountRepository = userAccountRepository;
        this.messagingTemplate = messagingTemplate;
        this.eventPublisher = eventPublisher;
    }

    @Async(AsyncConfig.NOTIFICATIONS_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onUserFollowed(UserFollowed event) {
        // Grouped (T40c): the target is the followed one's own profile (her followers), not each follower's
        safely("NEW_FOLLOWER", () -> userAccountRepository.findById(event.followedId()).ifPresent(followed ->
                deliver(new NewNotification(NotificationType.NEW_FOLLOWER, event.followerId(), NotificationTargetType.USER,
                        followed.getUsername(), Map.of()), List.of(event.followedId()))));
    }

    /** To the owner of the private profile; the requester is the actor, the target her own username (inbox). */
    @Async(AsyncConfig.NOTIFICATIONS_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onFollowRequested(FollowRequested event) {
        safely("FOLLOW_REQUEST", () -> userAccountRepository.findById(event.requesterId()).ifPresent(requester ->
                deliver(new NewNotification(NotificationType.FOLLOW_REQUEST, event.requesterId(),
                        NotificationTargetType.USER, requester.getUsername(), Map.of()), List.of(event.ownerId()))));
    }

    /** To the requester; the target is the profile she can now open. */
    @Async(AsyncConfig.NOTIFICATIONS_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onFollowRequestApproved(FollowRequestApproved event) {
        safely("FOLLOW_REQUEST_APPROVED", () -> userAccountRepository.findById(event.ownerId()).ifPresent(owner ->
                deliver(new NewNotification(NotificationType.FOLLOW_REQUEST_APPROVED, event.ownerId(),
                        NotificationTargetType.USER, owner.getUsername(), Map.of()), List.of(event.requesterId()))));
    }

    @Async(AsyncConfig.NOTIFICATIONS_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onEventAttendeeJoined(EventAttendeeJoined event) {
        safely("EVENT_JOINED", () -> eventSource.find(event.eventId()).ifPresent(info -> {
            Map<String, Object> payload = eventPayload(info);
            payload.put("waitlisted", event.waitlisted());
            deliver(new NewNotification(NotificationType.EVENT_JOINED, event.userId(), NotificationTargetType.EVENT,
                    info.publicId().toString(), payload), List.of(info.organizerId()));
        }));
    }

    /** T87a (D-067.1): «X viene por primera vez», to the organizer and the host only. */
    @Async(AsyncConfig.NOTIFICATIONS_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onFirstTimerJoined(FirstTimerJoined event) {
        safely("EVENT_FIRST_TIMER", () -> eventSource.find(event.eventId()).ifPresent(info ->
                deliver(new NewNotification(NotificationType.EVENT_FIRST_TIMER, event.userId(), NotificationTargetType.EVENT,
                        info.publicId().toString(), eventPayload(info)), withoutActor(event.recipientIds(), event.userId()))));
    }

    /**
     * T87a: to the organizer, her event has no host any more. No actor: the text does not name her, and a block between
     * them must not hide it (a host who loses her place by a block is not announced at all, see EventService).
     */
    @Async(AsyncConfig.NOTIFICATIONS_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onEventHostLeft(EventHostLeft event) {
        safely("EVENT_HOST_LEFT", () -> eventSource.find(event.eventId()).ifPresent(info ->
                deliver(new NewNotification(NotificationType.EVENT_HOST_LEFT, null, NotificationTargetType.EVENT,
                        info.publicId().toString(), eventPayload(info)), List.of(event.organizerId()))));
    }

    @Async(AsyncConfig.NOTIFICATIONS_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onEventUpdated(EventUpdated event) {
        safely("EVENT_UPDATED", () -> eventSource.find(event.eventId()).ifPresent(info -> {
            Map<String, Object> payload = eventPayload(info);
            payload.put("changed", event.changedFields());
            deliver(new NewNotification(NotificationType.EVENT_UPDATED, liveActor(event.actorId()), NotificationTargetType.EVENT,
                    info.publicId().toString(), payload), eventSource.attendeeUserIds(event.eventId(), ACTIVE));
        }));
    }

    @Async(AsyncConfig.NOTIFICATIONS_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onEventCancelled(EventCancelled event) {
        safely("EVENT_CANCELLED", () -> eventSource.find(event.eventId()).ifPresent(info -> {
            Map<String, Object> payload = eventPayload(info);
            payload.put("reason", event.reason());
            deliver(new NewNotification(NotificationType.EVENT_CANCELLED, liveActor(event.actorId()), NotificationTargetType.EVENT,
                    info.publicId().toString(), payload), withoutActor(eventSource.attendeeUserIds(event.eventId(), ACTIVE), event.actorId()));
        }));
    }

    /**
     * T88: a quick notice of the organizer, to the people going (those in the chat). It is a notification, so its push
     * ignores the mute of the chat; blocks with her are filtered in {@link NotificationService#create}.
     */
    @Async(AsyncConfig.NOTIFICATIONS_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onEventNoticeSent(EventNoticeSent event) {
        safely("EVENT_NOTICE", () -> eventSource.find(event.eventId()).ifPresent(info -> {
            Map<String, Object> payload = eventPayload(info);
            payload.put("template", event.template().name());
            if (event.note() != null) {
                payload.put("note", event.note());
            }
            deliver(new NewNotification(NotificationType.EVENT_NOTICE, liveActor(event.actorId()), NotificationTargetType.EVENT,
                    info.publicId().toString(), payload), eventSource.attendeeUserIds(event.eventId(), Set.of(AttendeeStatus.GOING)));
        }));
    }

    /** T80a: an edit of a series, once per person (the first of its occurrences she is in), not once per occurrence. */
    @Async(AsyncConfig.NOTIFICATIONS_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onEventSeriesUpdated(EventSeriesUpdated event) {
        safely("EVENT_UPDATED", () -> onceEach(event.eventIds()).forEach((eventId, recipients) ->
                eventSource.find(eventId).ifPresent(info -> {
                    Map<String, Object> payload = eventPayload(info);
                    payload.put("changed", event.changedFields());
                    payload.put("series", true);
                    deliver(new NewNotification(NotificationType.EVENT_UPDATED, liveActor(event.actorId()),
                            NotificationTargetType.EVENT, info.publicId().toString(), payload), recipients);
                })));
    }

    /** T80a: a cancelled series, once per person (the first of its occurrences she was in). */
    @Async(AsyncConfig.NOTIFICATIONS_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onEventSeriesCancelled(EventSeriesCancelled event) {
        safely("EVENT_CANCELLED", () -> onceEach(event.eventIds()).forEach((eventId, recipients) ->
                eventSource.find(eventId).ifPresent(info -> {
                    Map<String, Object> payload = eventPayload(info);
                    payload.put("reason", event.reason());
                    payload.put("series", true);
                    deliver(new NewNotification(NotificationType.EVENT_CANCELLED, liveActor(event.actorId()),
                            NotificationTargetType.EVENT, info.publicId().toString(), payload),
                            withoutActor(recipients, event.actorId()));
                })));
    }

    /** The people in these events (soonest first), each under the first one she is in. */
    private Map<Long, List<Long>> onceEach(List<Long> eventIds) {
        Map<Long, List<Long>> byEvent = new LinkedHashMap<>();
        Set<Long> seen = new java.util.HashSet<>();
        for (Long eventId : eventIds) {
            List<Long> recipients = eventSource.attendeeUserIds(eventId, ACTIVE).stream().filter(seen::add).toList();
            if (!recipients.isEmpty()) {
                byEvent.put(eventId, recipients);
            }
        }
        return byEvent;
    }

    /**
     * T59d (V-3): her community published an event in its name. To its members who are not banned, except who published
     * it and anybody blocked with her (NotificationService); each can turn it off in her settings. Opens the event.
     */
    @Async(AsyncConfig.NOTIFICATIONS_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onCommunityEventPublished(CommunityEventPublished event) {
        safely("COMMUNITY_EVENT_PUBLISHED", () -> eventSource.find(event.eventId()).ifPresent(info -> {
            Map<String, Object> payload = eventPayload(info);
            payload.put("communityName", event.communityName());
            payload.put("communitySlug", event.communitySlug());
            // T75: signed by the community, or her own event in it (the notice then speaks as her, the actor)
            payload.put("hosted", event.hosted());
            deliver(new NewNotification(NotificationType.COMMUNITY_EVENT_PUBLISHED, event.actorId(), NotificationTargetType.EVENT,
                    info.publicId().toString(), payload), eventSource.activeMemberIds(event.communityId()));
        }));
    }

    @Async(AsyncConfig.NOTIFICATIONS_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onAttendeePromoted(AttendeePromoted event) {
        safely("WAITLIST_PROMOTED", () -> eventSource.find(event.eventId()).ifPresent(info ->
                deliver(new NewNotification(NotificationType.WAITLIST_PROMOTED, null, NotificationTargetType.EVENT,
                        info.publicId().toString(), eventPayload(info)), List.of(event.userId()))));
    }

    /**
     * 24 h or 2 h before the start (T21): to everybody who is going. T62a: the 24 h one also to «Puede que sí», so she
     * decides; the 2 h one, not. No actor, so no block applies.
     */
    @Async(AsyncConfig.NOTIFICATIONS_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onEventReminder(EventReminder event) {
        safely("EVENT_REMINDER", () -> eventSource.find(event.eventId()).ifPresent(info -> {
            Map<String, Object> payload = eventPayload(info);
            payload.put("hoursBefore", event.hoursBefore());
            List<Long> recipients = eventSource.attendeeUserIds(event.eventId(), reminderAudience(event.hoursBefore()));
            // T80c (D-065.4a): the one of the day before of an occurrence offers «Esta semana no puedo», except to its
            // organizer, who cannot leave it
            if (event.hoursBefore() >= 24 && info.inSeries()) {
                Map<String, Object> skippable = new LinkedHashMap<>(payload);
                skippable.put("skipWeek", true);
                Collection<Long> others = recipients.stream().filter(id -> !id.equals(info.organizerId())).toList();
                if (!others.isEmpty()) {
                    deliver(new NewNotification(NotificationType.EVENT_REMINDER, null, NotificationTargetType.EVENT,
                            info.publicId().toString(), skippable), others);
                }
                recipients = recipients.contains(info.organizerId()) ? List.of(info.organizerId()) : List.of();
            }
            if (!recipients.isEmpty()) {
                deliver(new NewNotification(NotificationType.EVENT_REMINDER, null, NotificationTargetType.EVENT,
                        info.publicId().toString(), payload), recipients);
            }
        }));
    }

    /** T80c (D-065.4b): «¿Sigues en la serie?», to her only; it opens the next occurrence, where she answers. */
    @Async(AsyncConfig.NOTIFICATIONS_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onSeriesStillInAsked(SeriesStillInAsked event) {
        safely("EVENT_SERIES_STILL_IN", () -> eventSource.find(event.eventId()).ifPresent(info ->
                deliver(new NewNotification(NotificationType.EVENT_SERIES_STILL_IN, null, NotificationTargetType.EVENT,
                        info.publicId().toString(), eventPayload(info)), List.of(event.userId()))));
    }

    /** T79a (D-063): the event is over; those going are asked «¿Fuiste?». Not «Puede que sí», nor the waitlist. */
    @Async(AsyncConfig.NOTIFICATIONS_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onEventCelebrated(EventCelebrated event) {
        safely("EVENT_DID_YOU_GO", () -> eventSource.find(event.eventId()).ifPresent(info ->
                deliver(new NewNotification(NotificationType.EVENT_DID_YOU_GO, null, NotificationTargetType.EVENT,
                        info.publicId().toString(), eventPayload(info)),
                        eventSource.attendeeUserIds(event.eventId(), Set.of(AttendeeStatus.GOING)))));
    }

    @Async(AsyncConfig.NOTIFICATIONS_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onAddedToGroup(AddedToGroup event) {
        safely("ADDED_TO_GROUP", () -> {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("groupName", event.groupName());
            deliver(new NewNotification(NotificationType.ADDED_TO_GROUP, event.actorId(), NotificationTargetType.CONVERSATION,
                    event.conversationId().toString(), payload), event.recipientIds());
        });
    }

    @Async(AsyncConfig.NOTIFICATIONS_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onJoinRequested(JoinRequested event) {
        safely("COMMUNITY_JOIN_REQUEST", () -> deliver(new NewNotification(NotificationType.COMMUNITY_JOIN_REQUEST,
                event.requesterId(), NotificationTargetType.COMMUNITY, event.communitySlug(),
                communityPayload(event.communityName())), event.staffIds()));
    }

    @Async(AsyncConfig.NOTIFICATIONS_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onJoinRequestDecided(JoinRequestDecided event) {
        NotificationType type = event.approved() ? NotificationType.COMMUNITY_JOIN_APPROVED : NotificationType.COMMUNITY_JOIN_REJECTED;
        // A rejection does not say which moderator decided
        Long actor = event.approved() ? event.actorId() : null;
        safely(type.name(), () -> deliver(new NewNotification(type, actor, NotificationTargetType.COMMUNITY,
                event.communitySlug(), communityPayload(event.communityName())), List.of(event.requesterId())));
    }

    /** T66: «X ahora es Y», to the members of the absorbed community now in the kept one. No actor: the panel is not shown. */
    @Async(AsyncConfig.NOTIFICATIONS_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onCommunitiesMerged(CommunitiesMerged event) {
        safely("COMMUNITY_MERGED", () -> {
            Map<String, Object> payload = communityPayload(event.communityName());
            payload.put("fromName", event.fromName());
            deliver(new NewNotification(NotificationType.COMMUNITY_MERGED, null, NotificationTargetType.COMMUNITY,
                    event.communitySlug(), payload), event.recipientIds());
        });
    }

    /** To the author of the post; the actor herself and blocks are filtered in {@link NotificationService#create}. */
    @Async(AsyncConfig.NOTIFICATIONS_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onPostCommented(PostCommented event) {
        safely("POST_COMMENT", () -> {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("excerpt", event.excerpt());
            deliver(new NewNotification(NotificationType.POST_COMMENT, event.commenterId(), NotificationTargetType.POST,
                    event.postPublicId().toString(), payload), List.of(event.postAuthorId()));
        });
    }

    /** T55e (D-050): to the author of the post; the liker herself and blocks are filtered in {@link NotificationService#create}. */
    @Async(AsyncConfig.NOTIFICATIONS_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onPostLiked(PostLiked event) {
        if (event.postAuthorId() == null) {
            return;
        }
        safely("POST_LIKED", () -> deliver(new NewNotification(NotificationType.POST_LIKED, event.likerId(),
                NotificationTargetType.POST, event.postPublicId().toString(), new LinkedHashMap<>()), List.of(event.postAuthorId())));
    }

    /** T55e (D-050): to the author of the comment; the payload carries the post (to open it) and a short excerpt. */
    @Async(AsyncConfig.NOTIFICATIONS_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onCommentLiked(CommentLiked event) {
        safely("COMMENT_LIKED", () -> {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("postId", event.postPublicId().toString());
            payload.put("excerpt", event.excerpt());
            deliver(new NewNotification(NotificationType.COMMENT_LIKED, event.likerId(), NotificationTargetType.COMMENT,
                    event.commentPublicId().toString(), payload), List.of(event.commentAuthorId()));
        });
    }

    /**
     * The purge of an account cancels her events with her as the actor, and this listener runs after that commit: by
     * then she is deactivated or anonymised. The attendees are still told, but the row must not point at her (BUG-90).
     */
    private static Collection<Long> withoutActor(Collection<Long> recipients, Long actorId) {
        return recipients.stream().filter(id -> !id.equals(actorId)).toList();
    }

    private Long liveActor(Long actorId) {
        if (actorId == null) {
            return null;
        }
        return userAccountRepository.findById(actorId).filter(u -> !u.isDeactivated()).map(u -> actorId).orElse(null);
    }

    private static Map<String, Object> communityPayload(String communityName) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("communityName", communityName);
        return payload;
    }

    /** Title, start as a UTC instant and the event's own IANA zone: the client formats the time (D-019). */
    static Map<String, Object> eventPayload(EventInfo info) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("title", info.title());
        payload.put("startsAt", info.startsAt().toString());
        payload.put("timeZone", info.timezone());
        return payload;
    }

    private void deliver(NewNotification notification, Collection<Long> recipients) {
        List<Delivery> deliveries = notificationService.create(notification, recipients);
        for (Delivery delivery : deliveries) {
            messagingTemplate.convertAndSendToUser(String.valueOf(delivery.recipientId()), "/queue/notifications",
                    delivery.notification());
        }
        if (!deliveries.isEmpty()) {
            // T42b: the push dispatcher picks it up (its own thread pool); what it does never affects the notification
            eventPublisher.publishEvent(new NotificationsDelivered(deliveries));
        }
    }

    /** A notification that cannot be made is logged, not thrown: it must never undo or break what caused it. */
    private void safely(String what, Runnable work) {
        try {
            work.run();
        } catch (RuntimeException e) {
            log.error("Could not create {} notifications", what, e);
        }
    }
}
