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
    @NotBlank(message = "El título es obligatorio")
    @Size(max = 120, message = "El título no puede superar los 120 caracteres")
    String title,

    @Size(max = 4000, message = "La descripción no puede superar los 4000 caracteres")
    String description,

    @NotNull(message = "El tipo de evento es obligatorio")
    EventType type,

    @NotNull(message = "La fecha de inicio es obligatoria")
    Instant startsAt,

    Instant endsAt,

    @NotBlank(message = "La zona horaria es obligatoria")
    @Size(max = 40, message = "Zona horaria no válida")
    String timezone,

    @Size(max = 200, message = "El punto de encuentro no puede superar los 200 caracteres")
    String meetingPointName,

    @DecimalMin(value = "-90", message = "Latitud no válida") @DecimalMax(value = "90", message = "Latitud no válida")
    Double latitude,

    @DecimalMin(value = "-180", message = "Longitud no válida") @DecimalMax(value = "180", message = "Longitud no válida")
    Double longitude,

    @Size(max = 80, message = "La ciudad no puede superar los 80 caracteres")
    String city,

    @DecimalMin(value = "0.1", message = "La distancia debe ser positiva")
    @DecimalMax(value = "9999.9", message = "Distancia no válida")
    BigDecimal distanceKm,

    @Min(value = 0, message = "El desnivel no puede ser negativo") @Max(value = 20000, message = "Desnivel no válido")
    Integer elevationGainM,

    @Min(value = 1, message = "Debe haber al menos una plaza") @Max(value = 500, message = "Como máximo 500 plazas")
    Integer capacity,

    EventVisibility visibility,

    UUID communityId,

    EventLevel level,

    EventTerrain terrain,

    @Min(value = 120, message = "Ritmo no válido") @Max(value = 1200, message = "Ritmo no válido")
    Integer paceMinSPerKm,

    @Min(value = 120, message = "Ritmo no válido") @Max(value = 1200, message = "Ritmo no válido")
    Integer paceMaxSPerKm,

    Boolean noOneLeftBehind,

    @Min(value = 1, message = "La duración debe ser de al menos un minuto") @Max(value = 10080, message = "Como máximo una semana")
    Integer durationMin,

    @Size(max = 500, message = "El enlace de la ruta no puede superar los 500 caracteres")
    @Pattern(regexp = EventLinks.HTTPS, message = "El enlace de la ruta debe empezar por https://")
    String routeUrl,

    @Size(max = 500, message = "El enlace de inscripción no puede superar los 500 caracteres")
    @Pattern(regexp = EventLinks.HTTPS, message = "El enlace de inscripción debe empezar por https://")
    String externalUrl,

    Boolean hostedByCommunity,

    Boolean publish,

    // T95 (D-076): true = the visibility was chosen for this event (it may differ from the setting either way, within
    // what she may choose); absent = the old rule of T94, a visibility can only narrow the setting
    Boolean customVisibility,

    // T87a «Qué saber»: a photo of the meeting point (an EVENT_IMAGE upload of hers), what to bring, a stop on the way
    // (with an optional note) and where they regroup. All optional
    UUID meetingPointPhotoMediaId,

    @Size(max = 300, message = "«Qué llevar» no puede superar los 300 caracteres")
    String whatToBring,

    Boolean hasStop,

    @Size(max = 120, message = "La parada no puede superar los 120 caracteres")
    String stopNote,

    @Size(max = 200, message = "El punto de reagrupamiento no puede superar los 200 caracteres")
    String regroupPoint,

    // T80a (D-065): it repeats every week or every two weeks; absent = a single event
    @jakarta.validation.Valid
    RepeatDto repeat,

    // T84 (D-066.6): slugs of the active list, at most 3; absent or empty = none
    @Size(max = 3, message = "Como máximo 3 etiquetas")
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
