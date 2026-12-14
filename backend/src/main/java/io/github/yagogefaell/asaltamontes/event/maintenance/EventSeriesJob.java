package io.github.yagogefaell.asaltamontes.event.maintenance;

import java.time.Instant;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Limit;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import io.github.yagogefaell.asaltamontes.event.repository.EventSeriesRepository;
import io.github.yagogefaell.asaltamontes.event.service.EventSeriesService;

/**
 * T80a (D-065): once a day, every active series gets the occurrences it is missing to have {@link EventSeriesService#AHEAD}
 * still to start. Each series in its own transaction under its row lock, and each occurrence index is unique, so running
 * it twice (or on two instances) never makes one twice; a series that fails is logged and the rest go on. Missing a day
 * is harmless: there are always some weeks ahead.
 */
@Service
public class EventSeriesJob {

    private static final Logger log = LoggerFactory.getLogger(EventSeriesJob.class);
    private static final int PAGE = 100;

    private final EventSeriesRepository seriesRepository;
    private final EventSeriesService seriesService;

    public EventSeriesJob(EventSeriesRepository seriesRepository, EventSeriesService seriesService) {
        this.seriesRepository = seriesRepository;
        this.seriesService = seriesService;
    }

    @Scheduled(cron = "0 30 4 * * *", zone = "Europe/Madrid")
    public void run() {
        try {
            run(Instant.now());
        } catch (RuntimeException e) {
            // Tomorrow tries again; a failing run must not stop the schedule
            log.error("Event series failed", e);
        }
    }

    /** Returns how many occurrences it made. */
    public int run(Instant now) {
        int created = 0;
        long after = 0;
        while (true) {
            List<Long> ids = seriesRepository.findActiveIdsAfter(after, Limit.of(PAGE));
            for (Long id : ids) {
                try {
                    created += seriesService.maintain(id, now);
                } catch (RuntimeException e) {
                    log.error("Event series {} failed", id, e);
                }
            }
            if (ids.size() < PAGE) {
                break;
            }
            after = ids.get(ids.size() - 1);
        }
        if (created > 0) {
            log.info("Event series: {} occurrences created", created);
        }
        return created;
    }
}
