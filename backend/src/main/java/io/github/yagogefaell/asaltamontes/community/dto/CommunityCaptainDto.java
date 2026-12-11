package io.github.yagogefaell.asaltamontes.community.dto;

import io.github.yagogefaell.asaltamontes.community.domain.CommunityRole;

/** T65a: the owner or a moderator of a community, shown on its page (the UI calls both «capitanas»). */
public record CommunityCaptainDto(
    String username,
    String fullName,
    String profilePictureUrl,
    CommunityRole role
) {}
