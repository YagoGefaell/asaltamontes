package io.github.yagogefaell.asaltamontes.event.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Set;

import com.fasterxml.jackson.annotation.JsonIgnore;

import io.github.yagogefaell.asaltamontes.event.domain.EventLevel;
import io.github.yagogefaell.asaltamontes.event.domain.EventTerrain;
import io.github.yagogefaell.asaltamontes.event.domain.EventType;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Changes to an event (PATCH, D-020): an absent field stays as it is; an explicit {@code null} clears it if it is
 * optional (and is a 400 if it is required: title, type, startsAt, timezone). {@code present} holds the names of the
 * fields sent, which a record alone cannot tell from null. Community and hostedByCommunity cannot change. The visibility can be
 * chosen for this event (T95, D-076): kept when the setting changes; an explicit null follows the setting again.
 * {@code noOneLeftBehind} cannot be cleared: null is a 400 like the required fields.
 */
public record UpdateEventDto(
    @Size(min = 1, max = 120, message = "{validation.event.title.length}")
    @Pattern(regexp = "(?s).*\\S.*", message = "{validation.event.title.notEmpty}")
    String title,

    @Size(max = 4000, message = "{validation.event.description.size}")
    String description,

    EventType type,

    Instant startsAt,

    Instant endsAt,

    @Size(max = 40, message = "{validation.event.timezone.invalid}")
    String timezone,

    @Size(max = 200, message = "{validation.event.meetingPoint.size}")
    String meetingPointName,

    @DecimalMin(value = "-90", message = "{validation.lat.invalid}") @DecimalMax(value = "90", message = "{validation.lat.invalid}")
    Double latitude,

    @DecimalMin(value = "-180", message = "{validation.lng.invalid}") @DecimalMax(value = "180", message = "{validation.lng.invalid}")
    Double longitude,

    @Size(max = 80, message = "{validation.event.city.size}")
    String city,

    @DecimalMin(value = "0.1", message = "{validation.event.distance.positive}")
    @DecimalMax(value = "9999.9", message = "{validation.event.distance.invalid}")
    BigDecimal distanceKm,

    @Min(value = 0, message = "{validation.event.elevation.negative}") @Max(value = 20000, message = "{validation.event.elevation.invalid}")
    Integer elevationGainM,

    @Min(value = 1, message = "{validation.event.capacity.min}") @Max(value = 500, message = "{validation.event.capacity.max}")
    Integer capacity,

    EventLevel level,

    EventTerrain terrain,

    @Min(value = 120, message = "{validation.event.pace.invalid}") @Max(value = 1200, message = "{validation.event.pace.invalid}")
    Integer paceMinSPerKm,

    @Min(value = 120, message = "{validation.event.pace.invalid}") @Max(value = 1200, message = "{validation.event.pace.invalid}")
    Integer paceMaxSPerKm,

    Boolean noOneLeftBehind,

    @Min(value = 1, message = "{validation.event.duration.min}") @Max(value = 10080, message = "{validation.event.duration.max}")
    Integer durationMin,

    @Size(max = 500, message = "{validation.event.routeUrl.size}")
    @Pattern(regexp = EventLinks.HTTPS, message = "{validation.event.routeUrl.pattern}")
    String routeUrl,

    @Size(max = 500, message = "{validation.event.registrationUrl.size}")
    @Pattern(regexp = EventLinks.HTTPS, message = "{validation.event.registrationUrl.pattern}")
    String externalUrl,

    // T95 (D-076): chosen for this event, kept when the setting changes; null goes back to following the setting
    io.github.yagogefaell.asaltamontes.event.domain.EventVisibility visibility,

    // T87a «Qué saber» (see CreateEventDto). hasStop cannot be cleared: null is a 400
    java.util.UUID meetingPointPhotoMediaId,

    @Size(max = 300, message = "{validation.event.whatToBring.size}")
    String whatToBring,

    Boolean hasStop,

    @Size(max = 120, message = "{validation.event.stop.size}")
    String stopNote,

    @Size(max = 200, message = "{validation.event.regroupPoint.size}")
    String regroupPoint,

    // T84: slugs of the active list, at most 3; null or empty clears them
    @Size(max = 3, message = "{validation.event.tags.max}")
    java.util.List<String> tags,

    @JsonIgnore
    Set<String> present
) {
    public boolean has(String field) {
        return present != null && present.contains(field);
    }

    public UpdateEventDto withPresent(Set<String> fields) {
        return new UpdateEventDto(title, description, type, startsAt, endsAt, timezone, meetingPointName, latitude,
                longitude, city, distanceKm, elevationGainM, capacity, level, terrain, paceMinSPerKm, paceMaxSPerKm,
                noOneLeftBehind, durationMin, routeUrl, externalUrl, visibility, meetingPointPhotoMediaId, whatToBring, hasStop,
                stopNote, regroupPoint, tags, Set.copyOf(fields));
    }

    /** T80a: the same changes plus a new start (an edit of the time of a series, for one of its occurrences). */
    public UpdateEventDto withStartsAt(Instant start) {
        Set<String> fields = new java.util.HashSet<>(present == null ? Set.of() : present);
        fields.add("startsAt");
        return new UpdateEventDto(title, description, type, start, endsAt, timezone, meetingPointName, latitude,
                longitude, city, distanceKm, elevationGainM, capacity, level, terrain, paceMinSPerKm, paceMaxSPerKm,
                noOneLeftBehind, durationMin, routeUrl, externalUrl, visibility, meetingPointPhotoMediaId, whatToBring, hasStop,
                stopNote, regroupPoint, tags, Set.copyOf(fields));
    }
}
