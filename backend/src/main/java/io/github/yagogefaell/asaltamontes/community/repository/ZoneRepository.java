package io.github.yagogefaell.asaltamontes.community.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import io.github.yagogefaell.asaltamontes.community.domain.Zone;
import io.github.yagogefaell.asaltamontes.community.dto.AdminZoneDto;

public interface ZoneRepository extends JpaRepository<Zone, Long> {

    /**
     * Haversine in km from the centre of zone {@code z} to the point (:lat, :lng); the same formula as the events near
     * her (D-005: no PostGIS). The zones are a short list, so it runs on all the active ones.
     */
    String DISTANCE_TO_POINT = """
        (2 * 6371.0 * asin(least(1.0, sqrt(
            power(sin(radians(z.center_lat - :lat) / 2), 2)
            + cos(radians(:lat)) * cos(radians(z.center_lat)) * power(sin(radians(z.center_lng - :lng) / 2), 2)))))
        """;

    /** The same, from the centre of zone {@code z} to the place of community {@code c}. */
    String DISTANCE_TO_COMMUNITY = """
        (2 * 6371.0 * asin(least(1.0, sqrt(
            power(sin(radians(z.center_lat - c.latitude) / 2), 2)
            + cos(radians(c.latitude)) * cos(radians(z.center_lat)) * power(sin(radians(z.center_lng - c.longitude) / 2), 2)))))
        """;

    Optional<Zone> findByPublicId(UUID publicId);

    /** D-081: the zone of a place, the nearest active one whose radius holds it; empty outside every zone. */
    @Query(value = "SELECT z.id FROM zones z WHERE z.active AND " + DISTANCE_TO_POINT + " <= z.radius_km"
            + " ORDER BY " + DISTANCE_TO_POINT + ", z.id LIMIT 1", nativeQuery = true)
    Optional<Long> zoneAt(@Param("lat") double latitude, @Param("lng") double longitude);

    /**
     * D-081: after a zone is created or edited, every community with a place gets again the zone its place falls in
     * (also none). The old ones without place keep the zone their name gave them. Returns how many changed.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = """
        UPDATE communities c SET zone_id = x.zone_id
        FROM (
            SELECT c.id, (SELECT z.id FROM zones z WHERE z.active AND """ + DISTANCE_TO_COMMUNITY + """
                           <= z.radius_km ORDER BY """ + DISTANCE_TO_COMMUNITY + """
                          , z.id LIMIT 1) AS zone_id
            FROM communities c
            WHERE c.latitude IS NOT NULL
        ) x
        WHERE c.id = x.id AND c.zone_id IS DISTINCT FROM x.zone_id
        """, nativeQuery = true)
    int reassignCommunities();

    /** Every zone for the panel, with its live communities and whether none at all points at it ({@link #isInUse}). */
    @Query("""
        SELECT new io.github.yagogefaell.asaltamontes.community.dto.AdminZoneDto(
            z.publicId, z.slug, z.name, z.centerLat, z.centerLng, z.radiusKm, z.country, z.active,
            (SELECT COUNT(c) FROM Community c WHERE c.zoneId = z.id AND c.mergedIntoId IS NULL AND c.deletedAt IS NULL),
            CASE WHEN EXISTS (SELECT 1 FROM Community u WHERE u.zoneId = z.id) THEN false ELSE true END)
        FROM Zone z
        ORDER BY z.name ASC
    """)
    List<AdminZoneDto> findAllForAdmin(Limit limit);

    @Query("SELECT COUNT(z) > 0 FROM Zone z WHERE LOWER(z.name) = LOWER(:name) AND z.id <> :exceptId")
    boolean existsNameExcept(@Param("name") String name, @Param("exceptId") Long exceptId);

    boolean existsBySlug(String slug);

    @Query("SELECT COUNT(c) FROM Community c WHERE c.zoneId = :zoneId AND c.mergedIntoId IS NULL AND c.deletedAt IS NULL")
    long countLiveCommunities(@Param("zoneId") Long zoneId);

    /** Any community, also a deleted or merged one: their rows still point at the zone. */
    @Query("SELECT COUNT(c) > 0 FROM Community c WHERE c.zoneId = :zoneId")
    boolean isInUse(@Param("zoneId") Long zoneId);
}
