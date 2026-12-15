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
    @Size(min = 1, max = 120, message = "El título debe tener entre 1 y 120 caracteres")
    @Pattern(regexp = "(?s).*\\S.*", message = "El campo title no puede quedar vacío")
    String title,

    @Size(max = 4000, message = "La descripción no puede superar los 4000 caracteres")
    String description,

    EventType type,

    Instant startsAt,

    Instant endsAt,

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

    // T95 (D-076): chosen for this event, kept when the setting changes; null goes back to following the setting
    io.github.yagogefaell.asaltamontes.event.domain.EventVisibility visibility,

    // T87a «Qué saber» (see CreateEventDto). hasStop cannot be cleared: null is a 400
    java.util.UUID meetingPointPhotoMediaId,

    @Size(max = 300, message = "«Qué llevar» no puede superar los 300 caracteres")
    String whatToBring,

    Boolean hasStop,

    @Size(max = 120, message = "La parada no puede superar los 120 caracteres")
    String stopNote,

    @Size(max = 200, message = "El punto de reagrupamiento no puede superar los 200 caracteres")
    String regroupPoint,

    // T84: slugs of the active list, at most 3; null or empty clears them
    @Size(max = 3, message = "Como máximo 3 etiquetas")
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
