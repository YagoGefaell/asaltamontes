package io.github.yagogefaell.asaltamontes.message.dto;

import java.util.UUID;

/**
 * Sent to /user/queue/message-deletions when a message is deleted: clients drop it from the chat. {@code reason} is
 * AUTHOR (her own, D-030: "Mensaje eliminado") or MODERATION ("Mensaje eliminado por moderación").
 */
public record MessageDeletedDto(
    UUID conversationId,
    UUID messageId,
    String reason
) {
    public static final String REASON_AUTHOR = "AUTHOR";
    public static final String REASON_MODERATION = "MODERATION";
}
