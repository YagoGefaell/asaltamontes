package io.github.yagogefaell.asaltamontes.event.maintenance;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.yagogefaell.asaltamontes.event.service.EventCelebrated;

/**
 * «¿Fuiste?» (T79a, D-063), every 5 minutes. An event is celebrated at its start plus its duration, or 3 h after the
 * start without one (D-052.11). Like the reminders, each event is claimed with one
 * {@code UPDATE ... WHERE celebrated_at IS NULL ... RETURNING id}, so it is asked once however often or on how many
 * instances the job runs. Only events celebrated in the last day are claimed: a job that was down longer does not ask
 * about old ones, and the events that were over before this existed are never asked about.
 */
@Service
public class EventAttendanceJob {

    /** How late a celebration can still be asked about. */
    static final Duration CATCH_UP = Duration.ofDays(1);
    /** The longest duration an event can have (EventService: a week), so the start bounds the scan. */
    private static final Duration MAX_DURATION = Duration.ofDays(7);

    private static final Logger log = LoggerFactory.getLogger(EventAttendanceJob.class);

    private final JdbcTemplate jdbcTemplate;
    private final TransactionTemplate transactionTemplate;
    private final ApplicationEventPublisher eventPublisher;

    public EventAttendanceJob(JdbcTemplate jdbcTemplate, TransactionTemplate transactionTemplate,
                              ApplicationEventPublisher eventPublisher) {
        this.jdbcTemplate = jdbcTemplate;
        this.transactionTemplate = transactionTemplate;
        this.eventPublisher = eventPublisher;
    }

    @Scheduled(fixedDelayString = "PT5M", initialDelayString = "PT2M")
    public void run() {
        try {
            run(Instant.now());
        } catch (RuntimeException e) {
            // The next tick tries again; a failing tick must not stop the schedule
            log.error("Event attendance questions failed", e);
        }
    }

    /** Returns how many events were claimed. */
    public int run(Instant now) {
        List<Long> claimed = transactionTemplate.execute(status -> {
            List<Long> ids = jdbcTemplate.queryForList("""
                    UPDATE events SET celebrated_at = ?
                    WHERE celebrated_at IS NULL AND status = 'SCHEDULED'
                      AND starts_at > ? AND starts_at <= ?
                      AND starts_at + COALESCE(duration_min * interval '1 minute', ends_at - starts_at, interval '3 hours')
                          BETWEEN ? AND ?
                    RETURNING id
                    """, Long.class,
                    Timestamp.from(now), Timestamp.from(now.minus(CATCH_UP).minus(MAX_DURATION)), Timestamp.from(now),
                    Timestamp.from(now.minus(CATCH_UP)), Timestamp.from(now));
            ids.forEach(id -> eventPublisher.publishEvent(new EventCelebrated(id)));
            return ids;
        });
        int total = claimed == null ? 0 : claimed.size();
        if (total > 0) {
            log.info("Event attendance: {} events asked «¿Fuiste?»", total);
        }
        return total;
    }
}
