package io.github.yagogefaell.asaltamontes.message.service;

import java.util.UUID;

/** A message was deleted (by its author or by moderation): ChatMessageBroadcaster tells the participants after the commit. */
public record MessageDeletedEvent(UUID conversationId, UUID messageId, String reason) {
}
