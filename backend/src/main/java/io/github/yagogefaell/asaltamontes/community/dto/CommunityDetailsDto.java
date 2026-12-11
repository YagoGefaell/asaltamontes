package io.github.yagogefaell.asaltamontes.community.dto;

import java.util.UUID;

import io.github.yagogefaell.asaltamontes.community.domain.CommunityRole;
import io.github.yagogefaell.asaltamontes.community.domain.CommunityVisibility;

/**
 * {@code role} is null for anyone who is not an (unbanned) member, and {@code joinRequested} says she has a pending
 * request in a private community; neither reveals a ban.
 */
public record CommunityDetailsDto(
    UUID id,
    String name,
    String slug,
    String description,
    String imageUrl,
    CommunityRole role,
    Long memberCount,
    CommunityVisibility visibility,
    String city,
    String province,
    boolean joinRequested,
    boolean verified,
    // T94 (D-075): who sees its events, PUBLIC or COMMUNITY
    io.github.yagogefaell.asaltamontes.event.domain.EventVisibility eventVisibility,
    // T95: any member may open one of its events to everyone (otherwise only its captains)
    boolean membersOpenEvents,
    // T65c (D-052.6): she is still in the archived chat of the community and it has messages; the settings link to it
    boolean archivedChat,
    // T82 (D-064.2): its zone; null for an old community not placed yet
    ZoneDto zone
) {
    /** For the JPQL projections, which cannot build the nested zone: a null slug means no zone. */
    public CommunityDetailsDto(UUID id, String name, String slug, String description, String imageUrl, CommunityRole role,
                               Long memberCount, CommunityVisibility visibility, String city, String province,
                               boolean joinRequested, boolean verified,
                               io.github.yagogefaell.asaltamontes.event.domain.EventVisibility eventVisibility,
                               boolean membersOpenEvents, boolean archivedChat,
                               String zoneSlug, String zoneName, String zoneCountry) {
        this(id, name, slug, description, imageUrl, role, memberCount, visibility, city, province, joinRequested, verified,
                eventVisibility, membersOpenEvents, archivedChat,
                zoneSlug == null ? null : new ZoneDto(zoneSlug, zoneName, zoneCountry));
    }
}
