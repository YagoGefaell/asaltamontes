package io.github.yagogefaell.asaltamontes.post.service;

import java.util.UUID;

/** T55e: a like that was really added to a post (not a repeated one). The author is null on posts with no author. */
public record PostLiked(UUID postPublicId, Long postAuthorId, Long likerId) {
}
