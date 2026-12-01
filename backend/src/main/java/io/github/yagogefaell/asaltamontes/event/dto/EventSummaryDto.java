package io.github.yagogefaell.asaltamontes.event.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import io.github.yagogefaell.asaltamontes.event.domain.EventLevel;
import io.github.yagogefaell.asaltamontes.event.domain.EventTerrain;
import io.github.yagogefaell.asaltamontes.event.domain.EventType;

/** An event in a listing (T15a). */
public record EventSummaryDto(
    UUID id,
    String title,
    EventType type,
    Instant startsAt,
    String timezone,
    String meetingPointName,
    String city,
    BigDecimal distanceKm,
    Integer elevationGainM,
    Integer capacity,
    int attendeeCount,
    String communitySlug,
    String communityName,
    boolean communityVerified,
    String organizerUsername,
    String imageUrl,
    // Meeting point; null when the event has none (BUG-062)
    Double latitude,
    Double longitude,
    // Up to 3 people going, oldest first, without blocked ones in either direction (T31)
    List<EventAttendeePreviewDto> attendeePreview,
    // Started and not over yet (BUG-128): shown as «En curso»
    boolean inProgress,
    // Her own place in it (T56b): GOING or WAITLIST, null when she is not in. The app highlights hers
    String myStatus,
    // T57a: the chips of the card (UX-1) and who signs it
    EventLevel level,
    EventTerrain terrain,
    Integer paceMinSPerKm,
    Integer paceMaxSPerKm,
    boolean noOneLeftBehind,
    boolean hostedByCommunity,
    // T61: set when she sees only a zone. latitude/longitude are then its centre (shifted once from the point, at most this
    // far away) and meetingPointName is null; null when she sees the exact point
    Integer approxRadiusM
) {

    /** Without preview: the projection of the listing query, which adds it afterwards in one extra query. */
    public EventSummaryDto(UUID id, String title, EventType type, Instant startsAt, String timezone,
            String meetingPointName, String city, BigDecimal distanceKm, Integer elevationGainM,
            Integer capacity, int attendeeCount, String communitySlug, String communityName, boolean communityVerified,
            String organizerUsername, String imageUrl, Double latitude, Double longitude, boolean inProgress,
            EventLevel level, EventTerrain terrain, Integer paceMinSPerKm, Integer paceMaxSPerKm, boolean noOneLeftBehind,
            boolean hostedByCommunity, Integer approxRadiusM) {
        this(id, title, type, startsAt, timezone, meetingPointName, city, distanceKm, elevationGainM, capacity,
                attendeeCount, communitySlug, communityName, communityVerified, organizerUsername, imageUrl, latitude, longitude,
                List.of(), inProgress, null, level, terrain, paceMinSPerKm, paceMaxSPerKm, noOneLeftBehind, hostedByCommunity,
                approxRadiusM);
    }

    public EventSummaryDto withAttendeePreview(List<EventAttendeePreviewDto> preview) {
        return new EventSummaryDto(id, title, type, startsAt, timezone, meetingPointName, city, distanceKm,
                elevationGainM, capacity, attendeeCount, communitySlug, communityName, communityVerified, organizerUsername,
                imageUrl, latitude, longitude, preview, inProgress, myStatus, level, terrain, paceMinSPerKm, paceMaxSPerKm,
                noOneLeftBehind, hostedByCommunity, approxRadiusM);
    }

    public EventSummaryDto withMyStatus(String status) {
        return new EventSummaryDto(id, title, type, startsAt, timezone, meetingPointName, city, distanceKm,
                elevationGainM, capacity, attendeeCount, communitySlug, communityName, communityVerified, organizerUsername,
                imageUrl, latitude, longitude, attendeePreview, inProgress, status, level, terrain, paceMinSPerKm, paceMaxSPerKm,
                noOneLeftBehind, hostedByCommunity, approxRadiusM);
    }

    /** T61: the exact point, for whoever may see it (going, organizer, staff of its community). */
    public EventSummaryDto withExactPoint(String exactName, Double exactLatitude, Double exactLongitude) {
        return new EventSummaryDto(id, title, type, startsAt, timezone, exactName, city, distanceKm,
                elevationGainM, capacity, attendeeCount, communitySlug, communityName, communityVerified, organizerUsername,
                imageUrl, exactLatitude, exactLongitude, attendeePreview, inProgress, myStatus, level, terrain, paceMinSPerKm,
                paceMaxSPerKm, noOneLeftBehind, hostedByCommunity, null);
    }
}
