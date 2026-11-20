package io.github.yagogefaell.asaltamontes.message.dto;

import java.util.UUID;

/** A chat just found or created. {@code mute} is whether the caller muted it (T55c), so a profile can offer to unmute. */
public record ChatResponseDto(
    UUID conversationId,
    ChatMuteDto mute
) {

    public static final ChatMuteDto NOT_MUTED = new ChatMuteDto(false, false, null);

    /** A chat just created: nobody muted it yet. */
    public ChatResponseDto(UUID conversationId) {
        this(conversationId, NOT_MUTED);
    }
}
