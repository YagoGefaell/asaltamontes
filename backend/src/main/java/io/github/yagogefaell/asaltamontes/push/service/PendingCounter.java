package io.github.yagogefaell.asaltamontes.push.service;

import java.time.Instant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import io.github.yagogefaell.asaltamontes.message.repository.ConversationParticipantRepository;
import io.github.yagogefaell.asaltamontes.message.service.EventChatService;
import io.github.yagogefaell.asaltamontes.notification.repository.NotificationRepository;

/**
 * What the badge of the app icon shows (T49b, D-046): notifications not seen plus chats with unread messages, the
 * same two counts as the bell and the messages icon of the home header.
 */
@Component
public class PendingCounter {

    private static final Logger log = LoggerFactory.getLogger(PendingCounter.class);

    private final NotificationRepository notifications;
    private final ConversationParticipantRepository participants;

    public PendingCounter(NotificationRepository notifications, ConversationParticipantRepository participants) {
        this.notifications = notifications;
        this.participants = participants;
    }

    /** Null if it cannot be counted: the push goes out anyway and the icon keeps its number. */
    public Integer forUser(Long userId) {
        try {
            Instant now = Instant.now();
            EventChatService.LiveWindow live = EventChatService.LiveWindow.at(now);
            long total = notifications.countUnread(userId)
                    + participants.countUnreadChatsByUserId(userId, now, live.endedSince(), live.startedSince());
            return (int) Math.min(total, Integer.MAX_VALUE);
        } catch (RuntimeException e) {
            log.warn("Could not count the pending items for the badge ({})", e.getClass().getSimpleName());
            return null;
        }
    }
}
