package io.github.yagogefaell.asaltamontes.event.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import io.github.yagogefaell.asaltamontes.event.domain.EventLevel;
import io.github.yagogefaell.asaltamontes.event.domain.EventTerrain;
import io.github.yagogefaell.asaltamontes.event.domain.EventType;

/**
 * A public event as anyone sees it without a session (T60a, D-052.4, D-056.3, D-067.2): what it is, when, roughly where
 * (only the city, never the meeting point) and how many go, as a number. No faces, no names of attendees, no waitlist,
 * no organizer unless it is an official community. {@code PublicEventDtoTest} fails if a field is added here: think
 * twice before exposing anything else to the whole internet.
 */
public record PublicEventDto(
    UUID id,
    String title,
    EventType type,
    Instant startsAt,
    String timezone,
    Integer durationMin,
    String city,
    BigDecimal distanceKm,
    Integer elevationGainM,
    EventLevel level,
    EventTerrain terrain,
    Integer paceMinSPerKm,
    Integer paceMaxSPerKm,
    boolean noOneLeftBehind,
    Integer capacity,
    int attendeeCount,
    // Only for an event signed by an official community: «Quedada de Asaltamontes Vigo ✓»
    String communityName,
    String communitySlug
) {}
