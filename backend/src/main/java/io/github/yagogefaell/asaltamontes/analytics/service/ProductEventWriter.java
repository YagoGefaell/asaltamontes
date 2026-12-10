package io.github.yagogefaell.asaltamontes.analytics.service;

import java.time.Duration;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import io.github.yagogefaell.asaltamontes.infrastructure.config.AsyncConfig;
import io.github.yagogefaell.asaltamontes.infrastructure.ratelimit.RateLimiter;

/**
 * Stores the product events (T69a) in {@code product_events}. Only once the operation has committed (a rolled back join is
 * not measured), in its own small pool, so the request never waits for it and a failure here never reaches her: at
 * worst one row is lost, with a log line. The props pass the whitelist of their name first.
 * <p>
 * A cap per user and hour (and one for all the anonymous ones) keeps somebody who repeats a request on purpose from
 * filling the table: far above what a person does, and what goes over it is dropped without a word.
 */
@Component
public class ProductEventWriter {

    static final int MAX_PER_USER_PER_HOUR = 200;
    static final int MAX_ANONYMOUS_PER_HOUR = 2000;
    private static final Duration HOUR = Duration.ofHours(1);
    private static final Logger log = LoggerFactory.getLogger(ProductEventWriter.class);

    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;
    private final RateLimiter rateLimiter;

    public ProductEventWriter(JdbcTemplate jdbc, ObjectMapper objectMapper, RateLimiter rateLimiter) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
        this.rateLimiter = rateLimiter;
    }

    @Async(AsyncConfig.ANALYTICS_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onRecorded(ProductEventRecorded event) {
        try {
            write(event);
        } catch (RuntimeException | JsonProcessingException e) {
            // Measuring never breaks (nor slows) what she did
            log.warn("Could not store the product event {}: {}", event.name().value(), e.toString());
        }
    }

    void write(ProductEventRecorded event) throws JsonProcessingException {
        if (overCap(event.userId())) {
            return;
        }
        Map<String, Object> props = event.name().sanitize(event.props());
        jdbc.update("INSERT INTO product_events (name, user_id, event_id, community_id, props) VALUES (?, ?, ?, ?, CAST(? AS jsonb))",
                event.name().value(), event.userId(), event.eventId(), event.communityId(), objectMapper.writeValueAsString(props));
    }

    private boolean overCap(Long userId) {
        return userId == null
                ? rateLimiter.tryAcquire("product-events:anonymous", MAX_ANONYMOUS_PER_HOUR, HOUR) != 0
                : rateLimiter.tryAcquire("product-events:user:" + userId, MAX_PER_USER_PER_HOUR, HOUR) != 0;
    }
}
