package io.github.yagogefaell.asaltamontes.message.dto;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.UUID;

import io.github.yagogefaell.asaltamontes.message.domain.ChatType;

/**
 * One chat of the list. In a private chat {@code displayName} is the other one's full name (her username when she has
 * none) and {@code username} is her username, null in groups (T108).
 */
public record ChatSummaryDto(
    UUID conversationId,
    String displayName,
    String username,
    String displayImage,
    ChatType type,
    int unreadCount,
    String lastMessage,
    String lastMessageSenderName,
    LocalDateTime lastMessageAt,
    // T55c (D-049): muted for her; the list greys its unread count and leaves it out of the counters
    ChatMuteDto mute,
    // T130a (D-083): her private chat is a request the other has not accepted yet; she may send one message
    boolean awaitingAcceptance
) {

    /** The projection of the list queries: the raw end of the mute becomes its state now. */
    public ChatSummaryDto(UUID conversationId, String displayName, String username, String displayImage, ChatType type,
            int unreadCount, String lastMessage, String lastMessageSenderName, LocalDateTime lastMessageAt, Instant mutedUntil,
            Boolean awaitingAcceptance) {
        this(conversationId, displayName, username, displayImage, type, unreadCount, lastMessage, lastMessageSenderName, lastMessageAt,
                ChatMuteDto.of(mutedUntil, Instant.now()), Boolean.TRUE.equals(awaitingAcceptance));
    }
}