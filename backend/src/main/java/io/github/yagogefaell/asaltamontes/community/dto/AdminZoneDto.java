package io.github.yagogefaell.asaltamontes.community.dto;

import java.util.UUID;

/**
 * A zone in the panel (T82), with how many live communities are in it and whether it can be deleted: no community,
 * also a deleted or merged one, points at it (BUG-215).
 */
public record AdminZoneDto(UUID id, String slug, String name, double centerLat, double centerLng, double radiusKm,
                           String country, boolean active, long communityCount, boolean deletable) {
}
