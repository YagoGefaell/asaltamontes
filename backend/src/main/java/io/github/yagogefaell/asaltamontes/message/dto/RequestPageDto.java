package io.github.yagogefaell.asaltamontes.message.dto;

import java.util.List;

/**
 * One page of her message requests, most recent first (T130a). For the next page, ask again with before = nextBefore
 * (opaque token, D-021).
 */
public record RequestPageDto(
    List<ChatSummaryDto> items,
    boolean hasMore,
    String nextBefore
) {}
