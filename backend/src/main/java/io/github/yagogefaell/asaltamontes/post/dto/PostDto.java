package io.github.yagogefaell.asaltamontes.post.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import io.github.yagogefaell.asaltamontes.media.dto.MediaUrlsDto;

/**
 * A publication as the viewer sees it. {@code community} is null for a post on a profile. A community post is signed
 * by the community (D-032): {@code author} is null unless the viewer is the owner or a moderator of that community,
 * or wrote it herself. {@code duplicatesEvent} (V-6, T69c): whether an ADMIN marked it as «Duplica una quedada»; only
 * sent to an ADMIN, null for anyone else.
 */
public record PostDto(
        UUID id,
        String body,
        Instant createdAt,
        Author author,
        Community community,
        List<MediaUrlsDto> media,
        long likeCount,
        long commentCount,
        boolean likedByMe,
        boolean canDelete,
        Boolean duplicatesEvent) {

    /** {@code verified}: the account carries the ✓ (T77). */
    public record Author(String username, String fullName, String profilePictureUrl, boolean verified) {
    }

    public record Community(String slug, String name, String imageUrl, boolean verified) {
    }
}
