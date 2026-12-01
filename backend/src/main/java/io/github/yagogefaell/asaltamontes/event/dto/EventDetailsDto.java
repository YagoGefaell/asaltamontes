package io.github.yagogefaell.asaltamontes.event.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import io.github.yagogefaell.asaltamontes.event.domain.AttendeeStatus;
import io.github.yagogefaell.asaltamontes.event.domain.EventLevel;
import io.github.yagogefaell.asaltamontes.event.domain.EventStatus;
import io.github.yagogefaell.asaltamontes.event.domain.EventTerrain;
import io.github.yagogefaell.asaltamontes.event.domain.EventType;
import io.github.yagogefaell.asaltamontes.event.domain.EventVisibility;
import io.github.yagogefaell.asaltamontes.event.domain.PointVisibility;

/**
 * One event as the requester sees it: myStatus is her own attendance (null if none), canEdit her rights. waitlistCount is
 * public (how many wait); myWaitlistPosition is only hers (null unless she is on the waitlist); the names and the order of
 * the waitlist are for the organizer alone (D-038.4).
 */
public record EventDetailsDto(
    UUID id,
    String title,
    String description,
    EventType type,
    EventStatus status,
    Instant startsAt,
    Instant endsAt,
    String timezone,
    String meetingPointName,
    Double latitude,
    Double longitude,
    String city,
    BigDecimal distanceKm,
    Integer elevationGainM,
    Integer capacity,
    int attendeeCount,
    EventVisibility visibility,
    UUID communityId,
    String communitySlug,
    String communityName,
    boolean communityVerified,
    String organizerUsername,
    String organizerFullName,
    String organizerPictureUrl,
    String imageUrl,
    String cancelReason,
    Instant cancelledAt,
    AttendeeStatus myStatus,
    boolean canEdit,
    int waitlistCount,
    Integer myWaitlistPosition,
    // Started and not over yet (BUG-128): shown as «En curso»
    boolean inProgress,
    // T57a: what a runner needs to decide whether to go
    EventLevel level,
    EventTerrain terrain,
    Integer paceMinSPerKm,
    Integer paceMaxSPerKm,
    boolean noOneLeftBehind,
    Integer durationMin,
    String routeUrl,
    String externalUrl,
    // Signed by the community: «Quedada de <comunidad> ✓»; otherwise «Quedada de <organizadora>»
    boolean hostedByCommunity,
    // T62a: how many said «Puede que sí». Public like attendeeCount; the names follow the rules of those going
    int maybeCount,
    // T61: EXACT or APPROXIMATE, what the organizer chose (the form shows it)
    PointVisibility pointVisibility,
    // T61: set when she sees only a zone: latitude/longitude are then its centre and meetingPointName is null
    Integer approxRadiusM
) {}
