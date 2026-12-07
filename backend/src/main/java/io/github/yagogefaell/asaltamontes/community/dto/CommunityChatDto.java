package io.github.yagogefaell.asaltamontes.community.dto;

import java.util.UUID;

/**
 * The archived chat of a community for one of its members who is still in it (T20, T65c): {@code conversationId} is
 * the public id of the group chat, which she reads and nobody writes.
 */
public record CommunityChatDto(UUID conversationId) {
}
