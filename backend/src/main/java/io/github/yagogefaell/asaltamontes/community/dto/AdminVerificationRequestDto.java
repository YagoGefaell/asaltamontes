package io.github.yagogefaell.asaltamontes.community.dto;

import java.time.Instant;
import java.util.UUID;

/** One row of the admin queue (T33). Reason and link are plain text. */
public record AdminVerificationRequestDto(
    UUID id,
    Community community,
    String requesterUsername,
    String reason,
    String link,
    Instant createdAt
) {
    public record Community(String slug, String name, String city, Long memberCount) {
    }
}
