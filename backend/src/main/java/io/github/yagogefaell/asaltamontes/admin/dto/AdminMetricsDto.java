package io.github.yagogefaell.asaltamontes.admin.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

/**
 * The product metrics of the panel (T69c, {@code docs/ai/METRICAS.md}): absolute numbers per ISO week (Monday to Sunday
 * in Europe/Madrid) of the last 12, the current one last. Only aggregated figures: no user, no event, no content. Every
 * list of a week holds one value per entry of {@code weeks}, in the same order; the monthly ones follow {@code months}.
 * Attendance is always a confirmed one (T79, D-063.4). From a cache of a few minutes ({@code generatedAt}).
 */
public record AdminMetricsDto(
        Instant generatedAt,
        List<LocalDate> weeks,
        List<YearMonth> months,
        Zone total,
        List<Zone> zones,
        Cohorts cohorts,
        List<Long> duplicatedAsPost,
        GateA gateA) {

    /**
     * The figures of a city: the zone of the community of the event (D-064) or, without one, the city of the event;
     * {@code name} null = events without either. {@code total} has every event (its people are counted once even if they
     * went out in several cities, so it is not the sum of the zones).
     * <ul>
     * <li>{@code uniqueAttendees}: people with at least one confirmed attendance at an event of the week (the main one).</li>
     * <li>{@code uniqueAttendeesByMonth}: the same per calendar month.</li>
     * <li>{@code celebratedEvents}: published events of the week that are over; {@code activeEvents}: those with 3 or more
     * confirmed attendees.</li>
     * <li>{@code activeOrganizers}: people who organised a published event that was over in the 30 days up to the end of
     * the week (or now, for the current one).</li>
     * </ul>
     */
    public record Zone(String name, List<Long> uniqueAttendees, List<Long> uniqueAttendeesByMonth, List<Long> celebratedEvents,
                       List<Long> activeEvents, List<Long> activeOrganizers) {}

    /**
     * Cohorts, all cities together (an account has no city). By the week of sign-up: {@code newUsers}, those of them
     * who signed up to an event (GOING) in their first 7 days ({@code activated7Days}) and those with a confirmed
     * attendance at an event that started in their first 14 days ({@code firstAttendance14Days}). By the week of their
     * first confirmed attendance in it: {@code attendees}, and those of them who went again in the next 30 days
     * ({@code returned30Days}). The last weeks can still go up.
     */
    public record Cohorts(List<Long> newUsers, List<Long> activated7Days, List<Long> firstAttendance14Days,
                          List<Long> attendees, List<Long> returned30Days) {}

    /**
     * Gate A (D-074.5, a follow-up metric since D-080.5): weeks in a row, up to the last one, with 3 or more confirmed
     * attendees at an event signed by a verified community of the zone of Vigo. The current week only adds when it is
     * already met; it never breaks the streak. {@code metByWeek} follows {@code weeks}.
     */
    public record GateA(int streakWeeks, int goalWeeks, List<Boolean> metByWeek) {}
}
