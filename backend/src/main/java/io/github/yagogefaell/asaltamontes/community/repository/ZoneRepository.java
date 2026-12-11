package io.github.yagogefaell.asaltamontes.community.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import io.github.yagogefaell.asaltamontes.community.domain.Zone;
import io.github.yagogefaell.asaltamontes.community.dto.AdminZoneDto;
import io.github.yagogefaell.asaltamontes.community.dto.ZoneDto;

public interface ZoneRepository extends JpaRepository<Zone, Long> {

    Optional<Zone> findByPublicId(UUID publicId);

    @Query("SELECT z FROM Zone z WHERE z.slug = :slug AND z.active = true")
    Optional<Zone> findActiveBySlug(@Param("slug") String slug);

    /** The zones a community may pick, by name. The list is short and curated; the limit only bounds it. */
    @Query("""
        SELECT new io.github.yagogefaell.asaltamontes.community.dto.ZoneDto(z.slug, z.name, z.country)
        FROM Zone z WHERE z.active = true
        ORDER BY z.name ASC
    """)
    List<ZoneDto> findActive(Limit limit);

    /** Every zone for the panel, with its live communities. */
    @Query("""
        SELECT new io.github.yagogefaell.asaltamontes.community.dto.AdminZoneDto(
            z.publicId, z.slug, z.name, z.centerLat, z.centerLng, z.radiusKm, z.country, z.active,
            (SELECT COUNT(c) FROM Community c WHERE c.zoneId = z.id AND c.mergedIntoId IS NULL AND c.deletedAt IS NULL))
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
