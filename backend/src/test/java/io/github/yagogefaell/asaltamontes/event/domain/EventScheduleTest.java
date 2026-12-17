package io.github.yagogefaell.asaltamontes.event.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class EventScheduleTest {

    private static final Instant NOW = Instant.parse("2026-12-17T12:00:00Z");

    @Test
    void withoutEnd_isInProgressAtTwoHours_andOverAtFour_likeTheAttendanceQuestion() {
        // BUG-194: the same 3 h as «¿Fuiste?» (D-052.11)
        assertThat(EventSchedule.isInProgress(NOW.minus(Duration.ofHours(2)), null, NOW)).isTrue();
        assertThat(EventSchedule.isOver(NOW.minus(Duration.ofHours(2)), null, NOW)).isFalse();
        assertThat(EventSchedule.isInProgress(NOW.minus(Duration.ofHours(4)), null, NOW)).isFalse();
        assertThat(EventSchedule.isOver(NOW.minus(Duration.ofHours(4)), null, NOW)).isTrue();
        assertThat(EventSchedule.endOf(NOW, null)).isEqualTo(NOW.plus(Duration.ofHours(3)));
    }

    @Test
    void withEnd_usesIt() {
        Instant start = NOW.minus(Duration.ofHours(4));
        assertThat(EventSchedule.isInProgress(start, NOW.plus(Duration.ofHours(1)), NOW)).isTrue();
        assertThat(EventSchedule.isInProgress(NOW.plus(Duration.ofMinutes(1)), null, NOW)).isFalse();
    }
}
