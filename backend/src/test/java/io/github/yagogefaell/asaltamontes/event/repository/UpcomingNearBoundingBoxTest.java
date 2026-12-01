package io.github.yagogefaell.asaltamontes.event.repository;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import io.github.yagogefaell.asaltamontes.event.repository.EventSearchRepository.Around;

/** T59a: the indexed box that goes before the haversine must never leave out a point of the circle. */
class UpcomingNearBoundingBoxTest {

    @ParameterizedTest
    @CsvSource({"42.24,-8.72,25", "42.24,-8.72,50", "0,0,50", "-45,170,50", "70,25,50", "89.9,0,50", "0,179.9,50"})
    void everyPointOfTheCircle_isInsideTheBox(double lat, double lng, double radiusKm) {
        double[] box = EventSearchRepositoryImpl.boundingBox(new Around(lat, lng, radiusKm));
        double angular = radiusKm / EventSearchRepositoryImpl.EARTH_RADIUS_KM;
        double phi = Math.toRadians(lat);
        for (int bearing = 0; bearing < 360; bearing++) {
            double theta = Math.toRadians(bearing);
            // Destination point at that bearing and distance (same sphere as the haversine)
            double phi2 = Math.asin(Math.sin(phi) * Math.cos(angular) + Math.cos(phi) * Math.sin(angular) * Math.cos(theta));
            double lambda2 = Math.toRadians(lng) + Math.atan2(Math.sin(theta) * Math.sin(angular) * Math.cos(phi),
                    Math.cos(angular) - Math.sin(phi) * Math.sin(phi2));
            double lat2 = Math.toDegrees(phi2);
            double lng2 = ((Math.toDegrees(lambda2) + 540) % 360) - 180;
            assertThat(lat2).isBetween(box[0] - 1e-9, box[1] + 1e-9);
            assertThat(lng2).isBetween(box[2] - 1e-9, box[3] + 1e-9);
        }
    }

    @ParameterizedTest
    @CsvSource({"0,179.9", "0,-179.9", "89.9,0"})
    void nearTheAntimeridianOrAPole_theLongitudeIsNotNarrowed(double lat, double lng) {
        double[] box = EventSearchRepositoryImpl.boundingBox(new Around(lat, lng, 50));
        assertThat(box[2]).isEqualTo(-180);
        assertThat(box[3]).isEqualTo(180);
    }
}
