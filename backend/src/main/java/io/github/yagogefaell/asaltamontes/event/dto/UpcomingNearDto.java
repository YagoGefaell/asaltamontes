package io.github.yagogefaell.asaltamontes.event.dto;

import java.util.List;

/**
 * «Próximas cerca de ti» (T59a, V-1): the events of her communities and the public ones around her zone, soonest first.
 * {@code days} and {@code radiusKm} say how far it had to look (7 days and 25 km, or 14 and 50 when there were fewer
 * than 3); {@code radiusKm} is null when she has no zone and only her communities count.
 */
public record UpcomingNearDto(
    List<EventSummaryDto> events,
    int days,
    Integer radiusKm
) {}
