package io.github.yagogefaell.asaltamontes.analytics.maintenance;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.ZoneOffset;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/**
 * Retention of the product events (T69a): 13 months, enough to compare a month with the same one a year before. Deleted
 * in batches, each its own statement, so a large backlog never holds a long lock.
 */
@Service
public class ProductEventRetentionService {

    static final int RETENTION_MONTHS = 13;
    static final int BATCH_SIZE = 1000;

    private static final Logger log = LoggerFactory.getLogger(ProductEventRetentionService.class);

    private final JdbcTemplate jdbc;

    public ProductEventRetentionService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Scheduled(cron = "0 45 3 * * *")
    public void purge() {
        purge(Instant.now());
    }

    /** Returns how many rows were deleted. */
    public int purge(Instant now) {
        Timestamp cutoff = Timestamp.from(now.atZone(ZoneOffset.UTC).minusMonths(RETENTION_MONTHS).toInstant());
        int total = 0;
        int deleted;
        do {
            deleted = jdbc.update("""
                    DELETE FROM product_events WHERE id IN (
                        SELECT id FROM product_events WHERE created_at < ? LIMIT ?)
                    """, cutoff, BATCH_SIZE);
            total += deleted;
        } while (deleted == BATCH_SIZE);
        if (total > 0) {
            log.info("Product event retention: deleted {}", total);
        }
        return total;
    }
}
