package io.github.yagogefaell.asaltamontes.message.dto;

import java.util.UUID;

/** What a client says it is showing (T49a, D-046): app visible or not, and the chat open if any. */
public record PresenceCommandDto(boolean visible, UUID conversationId) {
}
