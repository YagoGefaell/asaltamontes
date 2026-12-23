package io.github.yagogefaell.asaltamontes.event.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import io.github.yagogefaell.asaltamontes.event.domain.EventLevel;
import io.github.yagogefaell.asaltamontes.event.domain.EventTerrain;
import io.github.yagogefaell.asaltamontes.event.domain.EventType;
import io.github.yagogefaell.asaltamontes.event.domain.EventVisibility;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * New event (T15a). Without visibility it is PUBLIC; COMMUNITY needs communityId. The timezone (IANA id) is required: the
 * time belongs to the place (D-019). T57a: level, terrain, pace (seconds per km), «nadie se queda atrás», duration (endsAt
 * is derived from it; an endsAt alone still works for old clients), route and registration links, and hostedByCommunity
 * (signed by the community: needs communityId and being its staff). T57b: {@code publish} false keeps it as a draft; true
 * publishes it and needs a real meeting point, distance, level and terrain (422 otherwise). Absent: as true (BUG-151).
 */
public record CreateEventDto(
    @NotBlank(message = "{validation.event.title.required}")
    @Size(max = 120, message = "{validation.event.title.size}")
    String title,

    @Size(max = 4000, message = "{validation.event.description.size}")
    String description,

    @NotNull(message = "{validation.event.type.required}")
    EventType type,

    @NotNull(message = "{validation.event.startsAt.required}")
    Instant startsAt,

    Instant endsAt,

    @NotBlank(message = "{validation.event.timezone.required}")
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

    EventVisibility visibility,

    UUID communityId,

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

    Boolean hostedByCommunity,

    Boolean publish,

    // T95 (D-076): true = the visibility was chosen for this event (it may differ from the setting either way, within
    // what she may choose); absent = the old rule of T94, a visibility can only narrow the setting
    Boolean customVisibility,

    // T87a «Qué saber»: a photo of the meeting point (an EVENT_IMAGE upload of hers), what to bring, a stop on the way
    // (with an optional note) and where they regroup. All optional
    UUID meetingPointPhotoMediaId,

    @Size(max = 300, message = "{validation.event.whatToBring.size}")
    String whatToBring,

    Boolean hasStop,

    @Size(max = 120, message = "{validation.event.stop.size}")
    String stopNote,

    @Size(max = 200, message = "{validation.event.regroupPoint.size}")
    String regroupPoint,

    // T80a (D-065): it repeats every week or every two weeks; absent = a single event
    @jakarta.validation.Valid
    RepeatDto repeat,

    // T84 (D-066.6): slugs of the active list, at most 3; absent or empty = none
    @Size(max = 3, message = "{validation.event.tags.max}")
    java.util.List<String> tags
) {

    /** The fields before T84: no tags. */
    public CreateEventDto(String title, String description, EventType type, Instant startsAt, Instant endsAt,
            String timezone, String meetingPointName, Double latitude, Double longitude, String city,
            BigDecimal distanceKm, Integer elevationGainM, Integer capacity, EventVisibility visibility, UUID communityId,
            EventLevel level, EventTerrain terrain, Integer paceMinSPerKm, Integer paceMaxSPerKm, Boolean noOneLeftBehind,
            Integer durationMin, String routeUrl, String externalUrl, Boolean hostedByCommunity, Boolean publish,
            Boolean customVisibility, UUID meetingPointPhotoMediaId, String whatToBring, Boolean hasStop, String stopNote,
            String regroupPoint, RepeatDto repeat) {
        this(title, description, type, startsAt, endsAt, timezone, meetingPointName, latitude, longitude, city,
                distanceKm, elevationGainM, capacity, visibility, communityId, level, terrain, paceMinSPerKm, paceMaxSPerKm,
                noOneLeftBehind, durationMin, routeUrl, externalUrl, hostedByCommunity, publish, customVisibility,
                meetingPointPhotoMediaId, whatToBring, hasStop, stopNote, regroupPoint, repeat, null);
    }

    /** The fields before T80a: a single event. */
    public CreateEventDto(String title, String description, EventType type, Instant startsAt, Instant endsAt,
            String timezone, String meetingPointName, Double latitude, Double longitude, String city,
            BigDecimal distanceKm, Integer elevationGainM, Integer capacity, EventVisibility visibility, UUID communityId,
            EventLevel level, EventTerrain terrain, Integer paceMinSPerKm, Integer paceMaxSPerKm, Boolean noOneLeftBehind,
            Integer durationMin, String routeUrl, String externalUrl, Boolean hostedByCommunity, Boolean publish,
            Boolean customVisibility, UUID meetingPointPhotoMediaId, String whatToBring, Boolean hasStop, String stopNote,
            String regroupPoint) {
        this(title, description, type, startsAt, endsAt, timezone, meetingPointName, latitude, longitude, city,
                distanceKm, elevationGainM, capacity, visibility, communityId, level, terrain, paceMinSPerKm, paceMaxSPerKm,
                noOneLeftBehind, durationMin, routeUrl, externalUrl, hostedByCommunity, publish, customVisibility,
                meetingPointPhotoMediaId, whatToBring, hasStop, stopNote, regroupPoint, (RepeatDto) null);
    }

    /** The fields before T87a: nothing in «Qué saber». */
    public CreateEventDto(String title, String description, EventType type, Instant startsAt, Instant endsAt,
            String timezone, String meetingPointName, Double latitude, Double longitude, String city,
            BigDecimal distanceKm, Integer elevationGainM, Integer capacity, EventVisibility visibility, UUID communityId,
            EventLevel level, EventTerrain terrain, Integer paceMinSPerKm, Integer paceMaxSPerKm, Boolean noOneLeftBehind,
            Integer durationMin, String routeUrl, String externalUrl, Boolean hostedByCommunity, Boolean publish,
            Boolean customVisibility) {
        this(title, description, type, startsAt, endsAt, timezone, meetingPointName, latitude, longitude, city,
                distanceKm, elevationGainM, capacity, visibility, communityId, level, terrain, paceMinSPerKm, paceMaxSPerKm,
                noOneLeftBehind, durationMin, routeUrl, externalUrl, hostedByCommunity, publish, customVisibility,
                null, null, null, null, null, null);
    }

    /** The fields before T95: the visibility can only narrow the setting. */
    public CreateEventDto(String title, String description, EventType type, Instant startsAt, Instant endsAt,
            String timezone, String meetingPointName, Double latitude, Double longitude, String city,
            BigDecimal distanceKm, Integer elevationGainM, Integer capacity, EventVisibility visibility, UUID communityId,
            EventLevel level, EventTerrain terrain, Integer paceMinSPerKm, Integer paceMaxSPerKm, Boolean noOneLeftBehind,
            Integer durationMin, String routeUrl, String externalUrl, Boolean hostedByCommunity, Boolean publish) {
        this(title, description, type, startsAt, endsAt, timezone, meetingPointName, latitude, longitude, city,
                distanceKm, elevationGainM, capacity, visibility, communityId, level, terrain, paceMinSPerKm, paceMaxSPerKm,
                noOneLeftBehind, durationMin, routeUrl, externalUrl, hostedByCommunity, publish, (Boolean) null);
    }

    /** The fields before T57a; the new ones stay empty. */
    public CreateEventDto(String title, String description, EventType type, Instant startsAt, Instant endsAt,
            String timezone, String meetingPointName, Double latitude, Double longitude, String city,
            BigDecimal distanceKm, Integer elevationGainM, Integer capacity, EventVisibility visibility, UUID communityId) {
        this(title, description, type, startsAt, endsAt, timezone, meetingPointName, latitude, longitude, city,
                distanceKm, elevationGainM, capacity, visibility, communityId, null, null, null, null, null, null, null,
                null, null, null);
    }
}
