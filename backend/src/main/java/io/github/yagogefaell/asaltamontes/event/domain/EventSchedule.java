package io.github.yagogefaell.asaltamontes.event.domain;

import java.time.Duration;
import java.time.Instant;

/**
 * Single source of truth for when an event is over (BUG-128): the derived FINISHED status and the SQL filter of the
 * listings both come from here, so they cannot disagree.
 */
public final class EventSchedule {

    /**
     * Without an end time, an event counts as finished this long after it starts. The same 3 h as «¿Fuiste?» (D-052.11,
     * {@code EventAttendanceJob}), so an event is never asked about while it still shows «En curso» (BUG-194).
     */
    public static final Duration DEFAULT_DURATION = Duration.ofHours(3);

    private EventSchedule() {
    }

    public static Instant endOf(Instant startsAt, Instant endsAt) {
        return endsAt != null ? endsAt : startsAt.plus(DEFAULT_DURATION);
    }

    /** Over once its end is in the past. */
    public static boolean isOver(Instant startsAt, Instant endsAt, Instant now) {
        return endOf(startsAt, endsAt).isBefore(now);
    }

    /** Started and not over (the caller also checks it was not cancelled). */
    public static boolean isInProgress(Instant startsAt, Instant endsAt, Instant now) {
        return !startsAt.isAfter(now) && !isOver(startsAt, endsAt, now);
    }
}
