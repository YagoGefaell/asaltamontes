package io.github.yagogefaell.asaltamontes.community.dto;

import java.util.UUID;

import io.github.yagogefaell.asaltamontes.community.domain.CommunityRole;
import io.github.yagogefaell.asaltamontes.community.domain.CommunityVisibility;

/**
 * A community in a list. {@code role} is the viewer's (null if she is not a member). {@code joinRequested}: she asked to
 * join this private community and is waiting (BUG-102), so the button shows «Solicitud enviada» after reloading too.
 */
public record CommunitySearchDto(
    UUID id,
    String name,
    String slug,
    String imageUrl,
    CommunityRole role,
    Long memberCount,
    CommunityVisibility visibility,
    String city,
    String province,
    boolean verified,
    boolean joinRequested
) {
    /** Lists where she cannot have a pending request (public communities only). */
    public CommunitySearchDto(UUID id, String name, String slug, String imageUrl, CommunityRole role, Long memberCount,
                              CommunityVisibility visibility, String city, String province, boolean verified) {
        this(id, name, slug, imageUrl, role, memberCount, visibility, city, province, verified, false);
    }
}
