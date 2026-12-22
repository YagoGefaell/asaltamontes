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
    // T77: the organizer carries the ✓ of a verified account
    boolean organizerVerified,
    String imageUrl,
    // Meeting point; null when the event has none (BUG-062)
    Double latitude,
    Double longitude,
    // Up to 3 people going, oldest first, without blocked ones in either direction (T31)
    List<EventAttendeePreviewDto> attendeePreview,
    // Started and not over yet (BUG-128): shown as «En curso»
    boolean inProgress,
    // Over (BUG-231): the card offers no action any more, not even leaving for whoever went
    boolean finished,
    // Her own place in it (T56b): GOING or WAITLIST, null when she is not in. The app highlights hers
    String myStatus,
    // T57a: the chips of the card (UX-1) and who signs it
    EventLevel level,
    EventTerrain terrain,
    Integer paceMinSPerKm,
    Integer paceMaxSPerKm,
    boolean noOneLeftBehind,
    boolean hostedByCommunity,
    // T84: its tags of the active list, in the order of the chips
    List<TagDto> tags
) {

    /** Without preview: the projection of the listing query, which adds it afterwards in one extra query. */
    public EventSummaryDto(UUID id, String title, EventType type, Instant startsAt, String timezone,
            String meetingPointName, String city, BigDecimal distanceKm, Integer elevationGainM,
            Integer capacity, int attendeeCount, String communitySlug, String communityName, boolean communityVerified,
            String organizerUsername, boolean organizerVerified, String imageUrl, Double latitude, Double longitude, boolean inProgress, boolean finished,
            EventLevel level, EventTerrain terrain, Integer paceMinSPerKm, Integer paceMaxSPerKm, boolean noOneLeftBehind,
            boolean hostedByCommunity) {
        this(id, title, type, startsAt, timezone, meetingPointName, city, distanceKm, elevationGainM, capacity,
                attendeeCount, communitySlug, communityName, communityVerified, organizerUsername, organizerVerified, imageUrl, latitude, longitude,
                List.of(), inProgress, finished, null, level, terrain, paceMinSPerKm, paceMaxSPerKm, noOneLeftBehind, hostedByCommunity,
                List.of());
    }

    public EventSummaryDto withAttendeePreview(List<EventAttendeePreviewDto> preview) {
        return new EventSummaryDto(id, title, type, startsAt, timezone, meetingPointName, city, distanceKm,
                elevationGainM, capacity, attendeeCount, communitySlug, communityName, communityVerified, organizerUsername,
                organizerVerified, imageUrl, latitude, longitude, preview, inProgress, finished, myStatus, level, terrain, paceMinSPerKm, paceMaxSPerKm,
                noOneLeftBehind, hostedByCommunity, tags);
    }

    public EventSummaryDto withMyStatus(String status) {
        return new EventSummaryDto(id, title, type, startsAt, timezone, meetingPointName, city, distanceKm,
                elevationGainM, capacity, attendeeCount, communitySlug, communityName, communityVerified, organizerUsername,
                organizerVerified, imageUrl, latitude, longitude, attendeePreview, inProgress, finished, status, level, terrain, paceMinSPerKm, paceMaxSPerKm,
                noOneLeftBehind, hostedByCommunity, tags);
    }

    public EventSummaryDto withTags(List<TagDto> eventTags) {
        return new EventSummaryDto(id, title, type, startsAt, timezone, meetingPointName, city, distanceKm,
                elevationGainM, capacity, attendeeCount, communitySlug, communityName, communityVerified, organizerUsername,
                organizerVerified, imageUrl, latitude, longitude, attendeePreview, inProgress, finished, myStatus, level, terrain, paceMinSPerKm, paceMaxSPerKm,
                noOneLeftBehind, hostedByCommunity, eventTags);
    }
}
