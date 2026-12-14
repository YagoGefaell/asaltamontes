package io.github.yagogefaell.asaltamontes.community.dto;

import java.util.List;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonInclude;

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
    // T82 (D-081): the zone its place falls in, given by the backend; null outside every zone
    ZoneDto zone,
    // D-081: its town (city and province above) with country and centre; null for an old community that has not picked it
    PlaceDto place,
    // T65a: only in GET /api/communities/{slug} (absent in the create and edit answers). Owner first, then moderators
    @JsonInclude(JsonInclude.Include.NON_NULL) List<CommunityCaptainDto> captains,
    // T65a: its published events (not drafts nor cancelled) that started in the last 30 days; only in the GET
    @JsonInclude(JsonInclude.Include.NON_NULL) Long eventsLast30Days
) {

    /**
     * The fields the JPQL queries project, which cannot build the nested records: a null slug means no zone, a null
     * latitude no place. The page fields are added by {@link #withPage}.
     */
    public CommunityDetailsDto(UUID id, String name, String slug, String description, String imageUrl, CommunityRole role,
                               Long memberCount, CommunityVisibility visibility, String city, String province,
                               boolean joinRequested, boolean verified,
                               io.github.yagogefaell.asaltamontes.event.domain.EventVisibility eventVisibility,
                               boolean membersOpenEvents, boolean archivedChat,
                               String zoneSlug, String zoneName, String zoneCountry,
                               String country, Double latitude, Double longitude) {
        this(id, name, slug, description, imageUrl, role, memberCount, visibility, city, province, joinRequested, verified,
                eventVisibility, membersOpenEvents, archivedChat,
                zoneSlug == null ? null : new ZoneDto(zoneSlug, zoneName, zoneCountry),
                place(city, province, country, latitude, longitude));
    }

    /** Without the page fields (the create and edit answers). */
    public CommunityDetailsDto(UUID id, String name, String slug, String description, String imageUrl, CommunityRole role,
                               Long memberCount, CommunityVisibility visibility, String city, String province,
                               boolean joinRequested, boolean verified,
                               io.github.yagogefaell.asaltamontes.event.domain.EventVisibility eventVisibility,
                               boolean membersOpenEvents, boolean archivedChat, ZoneDto zone, PlaceDto place) {
        this(id, name, slug, description, imageUrl, role, memberCount, visibility, city, province, joinRequested, verified,
                eventVisibility, membersOpenEvents, archivedChat, zone, place, null, null);
    }

    public CommunityDetailsDto withPage(List<CommunityCaptainDto> captains, long eventsLast30Days) {
        return new CommunityDetailsDto(id, name, slug, description, imageUrl, role, memberCount, visibility, city, province,
                joinRequested, verified, eventVisibility, membersOpenEvents, archivedChat, zone, place, captains, eventsLast30Days);
    }

    public static PlaceDto place(String city, String province, String country, Double latitude, Double longitude) {
        return latitude == null || longitude == null ? null : new PlaceDto(city, province, country, latitude, longitude);
    }
}
