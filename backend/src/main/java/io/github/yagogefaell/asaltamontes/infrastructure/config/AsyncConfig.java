package io.github.yagogefaell.asaltamontes.infrastructure.config;

import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionHandler;
import java.util.concurrent.ThreadPoolExecutor;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/**
 * Async execution for notifications (T18). The pool and its queue are bounded and, when they are full, the work is
 * dropped with a log line: the request thread is never blocked and memory never grows without limit.
 */
@Configuration
@EnableAsync
public class AsyncConfig {

    public static final String NOTIFICATIONS_EXECUTOR = "notificationExecutor";
    public static final String PUSH_EXECUTOR = "pushExecutor";
    public static final String ACTIVITY_EXECUTOR = "activityExecutor";
    public static final String ANALYTICS_EXECUTOR = "analyticsExecutor";

    private static final Logger log = LoggerFactory.getLogger(AsyncConfig.class);

    @Bean(NOTIFICATIONS_EXECUTOR)
    public Executor notificationExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setThreadNamePrefix("notifications-");
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(4);
        executor.setQueueCapacity(500);
        executor.setRejectedExecutionHandler(dropAndLog());
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(10);
        return executor;
    }

    /** Push (T42b): sending calls external services that can be slow, so it has its own pool and never competes with T18. */
    @Bean(PUSH_EXECUTOR)
    public Executor pushExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setThreadNamePrefix("push-");
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(4);
        executor.setQueueCapacity(1000);
        executor.setRejectedExecutionHandler((Runnable task, ThreadPoolExecutor pool) ->
                log.warn("Push queue full ({} queued): dropping a push task", pool.getQueue().size()));
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(10);
        return executor;
    }

    /** Last active day (T46a): one tiny UPDATE per user per day; if it is ever dropped, the next connection writes it. */
    @Bean(ACTIVITY_EXECUTOR)
    public Executor activityExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setThreadNamePrefix("activity-");
        executor.setCorePoolSize(1);
        executor.setMaxPoolSize(2);
        executor.setQueueCapacity(500);
        executor.setRejectedExecutionHandler((Runnable task, ThreadPoolExecutor pool) ->
                log.warn("Activity queue full ({} queued): dropping an activity task", pool.getQueue().size()));
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(5);
        return executor;
    }

    /** Product events (T69a): one tiny INSERT each; when the queue is full they are dropped (a measure, never a must). */
    @Bean(ANALYTICS_EXECUTOR)
    public Executor analyticsExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setThreadNamePrefix("analytics-");
        executor.setCorePoolSize(1);
        executor.setMaxPoolSize(2);
        executor.setQueueCapacity(1000);
        executor.setRejectedExecutionHandler((Runnable task, ThreadPoolExecutor pool) ->
                log.warn("Analytics queue full ({} queued): dropping a product event", pool.getQueue().size()));
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(5);
        return executor;
    }

    private static RejectedExecutionHandler dropAndLog() {
        return (Runnable task, ThreadPoolExecutor pool) ->
                log.warn("Notification queue full ({} queued): dropping a notification task", pool.getQueue().size());
    }
}
