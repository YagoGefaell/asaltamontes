package io.github.yagogefaell.asaltamontes.community.dto;

import java.time.LocalDate;
import java.util.List;

/**
 * T69c-2: the figures of a verified community for its captains. Only counts, never names or ids. Each list has one
 * value per entry of {@code weeks} (the Monday of each ISO week in Europe/Madrid, oldest first, the current one last).
 *
 * @param uniqueAttendees  people with a confirmed attendance at an event of the community that week, each once
 * @param celebratedEvents events of the community of that week that took place and are over
 * @param activeOrganizers people with an event of the community over in the 30 days up to the end of the week
 */
public record CommunityFiguresDto(
        List<LocalDate> weeks,
        List<Long> uniqueAttendees,
        List<Long> celebratedEvents,
        List<Long> activeOrganizers
) {
}
