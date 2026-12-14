package io.github.yagogefaell.asaltamontes.event.domain;

import java.math.BigDecimal;

/**
 * What every new occurrence of a series is created with (T80a): everything of an event but its date, its community and
 * who signs it, which belong to the series. Stored as JSON in {@code event_series.template}; editing the series changes it.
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
    boolean visibilityCustom
) {

    /** The fields of an event as they are now. */
    public static SeriesTemplate of(Event event) {
        return new SeriesTemplate(event.getTitle(), event.getDescription(), event.getType(), event.getDurationMin(),
                event.getMeetingPointName(), event.getLatitude(), event.getLongitude(), event.getCity(), event.getDistanceKm(),
                event.getElevationGainM(), event.getCapacity(), event.getLevel(), event.getTerrain(), event.getPaceMinSPerKm(),
                event.getPaceMaxSPerKm(), event.isNoOneLeftBehind(), event.getRouteUrl(), event.getExternalUrl(),
                event.getVisibility(), event.isVisibilityCustom());
    }

    /** Copies everything but the visibility, which the caller decides (the setting may have changed since). */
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
    }
}
