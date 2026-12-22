package io.github.yagogefaell.asaltamontes.message.dto;

import java.util.List;

/**
 * One page of a chat history, oldest first. To get the previous page, ask again with before = nextBefore
 * (opaque token, T30c). With ?after= (T11), hasMore means there are newer messages and nextBefore is null.
 * T130a (D-083): {@code request} and {@code awaitingAcceptance} as in {@link ChatResponseDto}, for a chat opened by its id.
 */
public record MessagePageDto(
    List<MessageDto> items,
    boolean hasMore,
    String nextBefore,
    boolean request,
    boolean awaitingAcceptance
) {

    public MessagePageDto(List<MessageDto> items, boolean hasMore, String nextBefore) {
        this(items, hasMore, nextBefore, false, false);
    }
}
