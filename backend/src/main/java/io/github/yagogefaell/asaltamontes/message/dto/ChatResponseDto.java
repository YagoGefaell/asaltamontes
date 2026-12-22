package io.github.yagogefaell.asaltamontes.message.dto;

import java.util.UUID;

/**
 * A chat just found or created. {@code mute} is whether the caller muted it (T55c), so a profile can offer to unmute.
 * T130a (D-083): {@code request} = it is a request to her that she has not decided on (links stay inert, no read
 * receipt); {@code awaitingAcceptance} = she sent it and the other has not accepted it, so she may send one message.
 */
public record ChatResponseDto(
    UUID conversationId,
    ChatMuteDto mute,
    boolean request,
    boolean awaitingAcceptance
) {

    public static final ChatMuteDto NOT_MUTED = new ChatMuteDto(false, false, null);

    public ChatResponseDto(UUID conversationId, ChatMuteDto mute) {
        this(conversationId, mute, false, false);
    }

    /** A chat just created: nobody muted it yet. */
    public ChatResponseDto(UUID conversationId) {
        this(conversationId, NOT_MUTED);
    }
}
