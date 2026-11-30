package io.github.yagogefaell.asaltamontes.post.service;

import java.util.UUID;

/** T55e: a like that was really added to a comment (not a repeated one). */
public record CommentLiked(UUID commentPublicId, UUID postPublicId, Long commentAuthorId, Long likerId, String excerpt) {
}
