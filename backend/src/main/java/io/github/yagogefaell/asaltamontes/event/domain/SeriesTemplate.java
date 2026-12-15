package io.github.yagogefaell.asaltamontes.event.domain;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * What every new occurrence of a series is created with (T80a): everything of an event but its date, its community and
 * who signs it, which belong to the series. Stored as JSON in {@code event_series.template}; editing the series changes it.
 * T80b: also «Qué saber» and the host of T87a (missing in the templates stored before: null / false). The photo and the
 * host are not copied by {@link #applyTo}: the photo may have been deleted since, and the host has to be going.
 * {@code hostId} is internal (never leaves the API; the data export leaves it out). T84: the slugs of its tags (missing
 * before: none); like the photo, not copied by {@link #applyTo} (a tag may have been deactivated since).
 */
public record SeriesTemplate(
    String title,
    String description,
    EventType type,
    Integer durationMin,
    String meetingPointName,
    Double latitude,
    Double longitude,
    String city,
    BigDecimal distanceKm,
    Integer elevationGainM,
    Integer capacity,
    EventLevel level,
    EventTerrain terrain,
    Integer paceMinSPerKm,
    Integer paceMaxSPerKm,
    boolean noOneLeftBehind,
    String routeUrl,
    String externalUrl,
    EventVisibility visibility,
    boolean visibilityCustom,
    UUID meetingPointPhotoMediaId,
    String meetingPointPhotoUrl,
    String whatToBring,
    boolean hasStop,
    String stopNote,
    String regroupPoint,
    Long hostId,
    java.util.List<String> tags
) {

    /** The fields of an event as they are now. */
    public static SeriesTemplate of(Event event) {
        return new SeriesTemplate(event.getTitle(), event.getDescription(), event.getType(), event.getDurationMin(),
                event.getMeetingPointName(), event.getLatitude(), event.getLongitude(), event.getCity(), event.getDistanceKm(),
                event.getElevationGainM(), event.getCapacity(), event.getLevel(), event.getTerrain(), event.getPaceMinSPerKm(),
                event.getPaceMaxSPerKm(), event.isNoOneLeftBehind(), event.getRouteUrl(), event.getExternalUrl(),
                event.getVisibility(), event.isVisibilityCustom(), event.getMeetingPointPhotoMediaId(),
                event.getMeetingPointPhotoUrl(), event.getWhatToBring(), event.isHasStop(), event.getStopNote(),
                event.getRegroupPoint(), event.getHost() == null ? null : event.getHost().getId(),
                event.getTags().stream().sorted(java.util.Comparator.comparingInt(Tag::getPosition)).map(Tag::getSlug).toList());
    }

    /** The same template with another host (null: none). */
    public SeriesTemplate withHostId(Long newHostId) {
        return new SeriesTemplate(title, description, type, durationMin, meetingPointName, latitude, longitude, city,
                distanceKm, elevationGainM, capacity, level, terrain, paceMinSPerKm, paceMaxSPerKm, noOneLeftBehind, routeUrl,
                externalUrl, visibility, visibilityCustom, meetingPointPhotoMediaId, meetingPointPhotoUrl, whatToBring, hasStop,
                stopNote, regroupPoint, newHostId, tags);
    }

    /**
     * Copies everything but the visibility, which the caller decides (the setting may have changed since), the photo and
     * the host (see above).
     */
    public void applyTo(Event event) {
        event.setTitle(title);
        event.setDescription(description);
        event.setType(type);
        event.setDurationMin(durationMin);
        event.setMeetingPointName(meetingPointName);
        event.setLatitude(latitude);
        event.setLongitude(longitude);
        event.setCity(city);
        event.setDistanceKm(distanceKm);
        event.setElevationGainM(elevationGainM);
        event.setCapacity(capacity);
        event.setLevel(level);
        event.setTerrain(terrain);
        event.setPaceMinSPerKm(paceMinSPerKm);
        event.setPaceMaxSPerKm(paceMaxSPerKm);
        event.setNoOneLeftBehind(noOneLeftBehind);
        event.setRouteUrl(routeUrl);
        event.setExternalUrl(externalUrl);
        event.setWhatToBring(whatToBring);
        event.setHasStop(hasStop);
        event.setStopNote(hasStop ? stopNote : null);
        event.setRegroupPoint(regroupPoint);
    }
}
