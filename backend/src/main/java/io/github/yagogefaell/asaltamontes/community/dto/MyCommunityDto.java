package io.github.yagogefaell.asaltamontes.community.dto;

import java.time.Instant;
import java.util.UUID;

import io.github.yagogefaell.asaltamontes.community.domain.CommunityRole;
import io.github.yagogefaell.asaltamontes.community.domain.CommunityVisibility;

/**
 * One of the caller's communities with what the "Comunidades" tab shows (T31c): the same fields as
 * {@link CommunitySearchDto}, plus its next meetup. The state of its chat left with T65c (the chats are archived).
 */
public record MyCommunityDto(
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
    // T94 (D-075): who sees its events; the event form tells it, it is not chosen there
    io.github.yagogefaell.asaltamontes.event.domain.EventVisibility eventVisibility,
    // T95: any member may open one of its events to everyone (the event form offers «Todas» then)
    boolean membersOpenEvents,
    NextEvent nextEvent
) {

    public record NextEvent(UUID id, String title, Instant startsAt, String timezone) {
    }
}
