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
    // T77: the organizer carries the ✓ of a verified account
    boolean organizerVerified,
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
    // T79a (D-063): when it was over and «¿Fuiste?» went out (null before); attendance can be marked for 7 days from it
    Instant celebratedAt,
    boolean attendanceOpen,
    // «N fueron»: confirmed attendances only. Null before the celebration, and for anybody but the organizer, the
    // administration and the captains of its community (not public)
    Integer attendedCount,
    // Her own answer (or the organizer's mark about her): null without confirming
    Boolean myAttended,
    // She sees and marks who went (the organizer, or the captains on a signed event)
    boolean canMarkAttendance,
    // T95 (D-076): its visibility was chosen for it, so a change of the setting does not touch it. Only for whoever can
    // edit it (it would hint at the private setting of the organizer); false for everybody else
    boolean customVisibility,
    // T95: what she may choose when editing it (empty if she cannot edit it)
    java.util.List<EventVisibility> visibilityChoices,
    // T87a (D-067.1): the host, chosen by the organizer among the people going. Only with a session (this DTO never goes
    // out without one: the public page is PublicEventDto, D-067.2); null without host or if a block stands in between
    String hostUsername,
    String hostFullName,
    String hostPictureUrl,
    // T87a «Qué saber»: photo of the meeting point, what to bring, a stop on the way (with an optional note) and where
    // they regroup
    String meetingPointPhotoUrl,
    String whatToBring,
    boolean hasStop,
    String stopNote,
    String regroupPoint,
    // T80a (D-065): the series it belongs to («Se repite cada martes»), or null
    EventSeriesDto series,
    // T84 (D-066.6): its tags of the active list, in the order of the chips
    java.util.List<TagDto> tags
) {}
