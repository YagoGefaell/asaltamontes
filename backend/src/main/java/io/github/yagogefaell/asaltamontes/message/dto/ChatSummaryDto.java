package io.github.yagogefaell.asaltamontes.message.dto;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.UUID;

import io.github.yagogefaell.asaltamontes.message.domain.ChatType;
import io.github.yagogefaell.asaltamontes.message.domain.ManagedBy;

public record ChatSummaryDto(
    UUID conversationId,
    String displayName,
    String displayImage,
    ChatType type,
    int unreadCount,
    String lastMessage,
    String lastMessageSenderName,
    LocalDateTime lastMessageAt,
    // T55c (D-049): muted for her; the list greys its unread count and leaves it out of the counters
    ChatMuteDto mute,
    // T67: the half of the list where it goes
    InboxFilter inbox
) {

    /** The projection of the list queries: the raw end of the mute becomes its state now. */
    public ChatSummaryDto(UUID conversationId, String displayName, String displayImage, ChatType type, int unreadCount,
            String lastMessage, String lastMessageSenderName, LocalDateTime lastMessageAt, Instant mutedUntil,
            ManagedBy managedBy) {
        this(conversationId, displayName, displayImage, type, unreadCount, lastMessage, lastMessageSenderName, lastMessageAt,
                ChatMuteDto.of(mutedUntil, Instant.now()), InboxFilter.of(managedBy));
    }
}
