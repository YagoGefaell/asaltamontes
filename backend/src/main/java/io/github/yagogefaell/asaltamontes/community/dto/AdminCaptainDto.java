package io.github.yagogefaell.asaltamontes.community.dto;

import io.github.yagogefaell.asaltamontes.community.domain.CommunityRole;

/**
 * T76 (D-061): a captain of a community as the panel sees her. {@code designated}: the administration made her a
 * coordinator from the panel; {@code association}: she is the association's account.
 */
public record AdminCaptainDto(
    String username,
    String fullName,
    String profilePictureUrl,
    CommunityRole role,
    boolean designated,
    boolean association
) {}
