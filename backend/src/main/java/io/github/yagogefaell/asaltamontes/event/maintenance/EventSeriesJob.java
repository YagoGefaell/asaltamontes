package io.github.yagogefaell.asaltamontes.event.maintenance;

import java.time.Instant;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Limit;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import io.github.yagogefaell.asaltamontes.event.repository.EventSeriesRepository;
import io.github.yagogefaell.asaltamontes.event.repository.EventSeriesRepository.MemberRef;
import io.github.yagogefaell.asaltamontes.event.service.EventSeriesService;
import io.github.yagogefaell.asaltamontes.event.service.SeriesStillInSettings;

/**
 * T80a (D-065): once a day, every active series gets the occurrences it is missing to have {@link EventSeriesService#AHEAD}
 * still to start. Each series in its own transaction under its row lock, and each occurrence index is unique, so running
 * it twice (or on two instances) never makes one twice; a series that fails is logged and the rest go on. Missing a day
 * is harmless: there are always some weeks ahead.
 *
 * <p>T80c (D-065.4b): then «¿Sigues en la serie?». First the members who did not answer in time leave the ones to come;
 * then those with several occurrences in a row without confirming are asked. Each member in its own transaction, claimed
 * once ({@link EventSeriesService#askStillIn}); one that fails is logged and the rest go on.
 */
@Service
public class EventSeriesJob {

    private static final Logger log = LoggerFactory.getLogger(EventSeriesJob.class);
    private static final int PAGE = 100;

    private final EventSeriesRepository seriesRepository;
    private final EventSeriesService seriesService;
    private final SeriesStillInSettings stillIn;

    public EventSeriesJob(EventSeriesRepository seriesRepository, EventSeriesService seriesService,
                          SeriesStillInSettings stillIn) {
        this.seriesRepository = seriesRepository;
        this.seriesService = seriesService;
        this.stillIn = stillIn;
    }

    @Scheduled(cron = "0 30 4 * * *", zone = "Europe/Madrid")
    public void run() {
        try {
            run(Instant.now());
        } catch (RuntimeException e) {
            // Tomorrow tries again; a failing run must not stop the schedule
            log.error("Event series failed", e);
        }
        try {
            stillIn(Instant.now());
        } catch (RuntimeException e) {
            log.error("Event series «¿Sigues?» failed", e);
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

    /** «¿Sigues en la serie?» (T80c): returns how many members were asked; the ones without an answer leave first. */
    public int stillIn(Instant now) {
        int dropped = forEachMember(
                (series, user, limit) -> seriesRepository.findStillInUnanswered(now.minus(stillIn.answerWindow()), series, user, limit),
                m -> seriesService.dropUnanswered(m.getSeriesId(), m.getUserId(), now.minus(stillIn.answerWindow()), now));
        int asked = forEachMember(
                (series, user, limit) -> seriesRepository.findStillInCandidates(stillIn.occurrences(), now.minus(stillIn.settle()),
                        series, user, limit),
                m -> seriesService.askStillIn(m.getSeriesId(), m.getUserId(), now));
        if (dropped > 0 || asked > 0) {
            log.info("Event series: {} members asked «¿Sigues?», {} left without answering", asked, dropped);
        }
        return asked;
    }

    private interface Page {
        List<MemberRef> after(Long seriesId, Long userId, int limit);
    }

    private interface Action {
        boolean apply(MemberRef member);
    }

    // Walks the members in (series, user) pages: what an action changes does not make the walk repeat or skip anyone
    private int forEachMember(Page page, Action action) {
        int done = 0;
        long series = 0;
        long user = 0;
        while (true) {
            List<MemberRef> members = page.after(series, user, PAGE);
            for (MemberRef member : members) {
                try {
                    if (action.apply(member)) {
                        done++;
                    }
                } catch (RuntimeException e) {
                    log.error("Event series {}: member {} failed", member.getSeriesId(), member.getUserId(), e);
                }
            }
            if (members.size() < PAGE) {
                return done;
            }
            MemberRef last = members.get(members.size() - 1);
            series = last.getSeriesId();
            user = last.getUserId();
        }
    }
}
