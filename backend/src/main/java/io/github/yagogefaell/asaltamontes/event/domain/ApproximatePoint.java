package io.github.yagogefaell.asaltamontes.event.domain;

import java.security.SecureRandom;

/**
 * The centre shown instead of the meeting point of an {@link PointVisibility#APPROXIMATE} event (T61). Drawn at random
 * once, uniformly in a disc of {@link #RADIUS_M} around the point, and stored: the same centre in every request (it
 * cannot be averaged) and nothing anyone could compute from public data (V50 does the same for the events before it).
 */
public final class ApproximatePoint {

    /** Radius of the zone drawn around the centre; the exact point is always inside it. */
    public static final int RADIUS_M = 500;

    private static final double METRES_PER_DEGREE = 111_320.0;
    private static final SecureRandom RANDOM = new SecureRandom();

    private ApproximatePoint() {}

    /**
     * Places {@code publicLatitude/publicLongitude} of the event: the point itself when it is EXACT, a new shifted
     * centre when it is APPROXIMATE, nothing without coordinates. Call it whenever the point or its visibility change.
     */
    public static void place(Event event) {
        Double lat = event.getLatitude();
        Double lng = event.getLongitude();
        if (lat == null || lng == null) {
            event.setPublicLatitude(null);
            event.setPublicLongitude(null);
            return;
        }
        if (event.getPointVisibility() == PointVisibility.EXACT) {
            event.setPublicLatitude(lat);
            event.setPublicLongitude(lng);
            return;
        }
        double angle = 2 * Math.PI * RANDOM.nextDouble();
        double distance = RADIUS_M * Math.sqrt(RANDOM.nextDouble());
        shift(event, distance * Math.cos(angle), distance * Math.sin(angle));
    }

    /**
     * The point moved from {@code fromLat/fromLng}: the centre keeps the same shift in metres (north, east) from it, so
     * moving the point a little several times does not give several independent centres to average. Without a previous
     * centre, or when the point is EXACT, it is the same as {@link #place}.
     */
    public static void move(Event event, double fromLat, double fromLng) {
        if (event.getPointVisibility() == PointVisibility.EXACT || event.getPublicLatitude() == null
                || event.getPublicLongitude() == null || event.getLatitude() == null || event.getLongitude() == null) {
            place(event);
            return;
        }
        double north = (event.getPublicLatitude() - fromLat) * METRES_PER_DEGREE;
        double dLng = event.getPublicLongitude() - fromLng;
        dLng = dLng > 180 ? dLng - 360 : dLng < -180 ? dLng + 360 : dLng;
        double east = dLng * METRES_PER_DEGREE * Math.max(Math.cos(Math.toRadians(fromLat)), 0.01);
        shift(event, north, east);
    }

    private static void shift(Event event, double northM, double eastM) {
        double lat = event.getLatitude();
        double lng = event.getLongitude();
        double centreLat = lat + northM / METRES_PER_DEGREE;
        double centreLng = lng + eastM / (METRES_PER_DEGREE * Math.max(Math.cos(Math.toRadians(lat)), 0.01));
        event.setPublicLatitude(Math.max(-90, Math.min(90, centreLat)));
        event.setPublicLongitude(centreLng > 180 ? centreLng - 360 : centreLng < -180 ? centreLng + 360 : centreLng);
    }
}
