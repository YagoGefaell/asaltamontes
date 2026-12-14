package io.github.yagogefaell.asaltamontes.community.dto;

import java.util.UUID;

/** A zone in the panel (T82), with how many communities are in it. */
public record AdminZoneDto(UUID id, String slug, String name, double centerLat, double centerLng, double radiusKm,
                           String country, boolean active, long communityCount) {
}
