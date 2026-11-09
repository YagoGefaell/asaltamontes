package io.github.yagogefaell.asaltamontes.support;

import static org.awaitility.Awaitility.await;

import java.time.Duration;
import java.util.concurrent.Executor;

import org.hibernate.SessionFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Component;

import jakarta.persistence.EntityManagerFactory;

/**
 * Counts the SQL statements a piece of test code runs (BUG-108, BUG-116).
 *
 * Hibernate statistics are global to the SessionFactory, so SQL run by other threads (async notification listeners,
 * mail, scheduled jobs) leaks into the window. Two defences: (1) wait until the async executors are idle before and
 * after the measured code; (2) run the code several times and keep the minimum, because stray statements can only add
 * to a count, never remove from it. The measured code must be repeatable (reads).
 */
@Component
public class StatementCounter {

    private static final int ATTEMPTS = 3;

    @Autowired private EntityManagerFactory entityManagerFactory;
    @Autowired @Qualifier("notificationExecutor") private Executor notificationExecutor;
    @Autowired @Qualifier("mailExecutor") private Executor mailExecutor;

    /** Statements run by {@code work}: the minimum over several runs, each starting from an idle application. */
    public long count(ThrowingRunnable work) throws Exception {
        var stats = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        stats.setStatisticsEnabled(true);
        long min = Long.MAX_VALUE;
        for (int i = 0; i < ATTEMPTS; i++) {
            awaitIdle();
            stats.clear();
            work.run();
            awaitIdle();
            min = Math.min(min, stats.getPrepareStatementCount());
        }
        return min;
    }

    /** Waits until the async executors have no running or queued work (setup code fires notification tasks). */
    public void awaitIdle() {
        for (Executor executor : new Executor[] {notificationExecutor, mailExecutor}) {
            var pool = ((ThreadPoolTaskExecutor) executor).getThreadPoolExecutor();
            await().atMost(Duration.ofSeconds(10)).pollInterval(Duration.ofMillis(25))
                    .until(() -> pool.getActiveCount() == 0 && pool.getQueue().isEmpty());
        }
    }

    @FunctionalInterface
    public interface ThrowingRunnable {
        void run() throws Exception;
    }
}
