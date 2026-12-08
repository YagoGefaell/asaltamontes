package io.github.yagogefaell.asaltamontes.recommendation;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Refreshes {@code community_activity_stats} (T32a): posts of the last 7 days, events within 30 days around now
 * (not cancelled) and chat messages of the last 7 days, per community. One upsert, then the rows that were not
 * touched (they dropped to zero) are deleted. Idempotent: running it twice leaves the same table.
 */
@Service
public class CommunityActivityStatsJob {

    private static final Logger log = LoggerFactory.getLogger(CommunityActivityStatsJob.class);

    private static final String UPSERT = """
        INSERT INTO community_activity_stats (community_id, posts_7d, events_30d, messages_7d, refreshed_at)
        SELECT a.community_id, a.posts_7d, a.events_30d, a.messages_7d, ?
        FROM (
            SELECT c.id AS community_id,
                   (SELECT count(*) FROM posts p
                     WHERE p.community_id = c.id AND p.deleted_at IS NULL AND p.created_at > ?) AS posts_7d,
                   (SELECT count(*) FROM events e
                     WHERE e.community_id = c.id AND e.status = 'SCHEDULED' AND e.starts_at BETWEEN ? AND ?) AS events_30d,
                   (SELECT count(*) FROM messages m
                     JOIN conversations cv ON cv.id = m.conversation_id
                     WHERE cv.managed_by = 'COMMUNITY' AND cv.managed_ref_id = c.id AND m.type = 'USER' AND m.sent_at > ?) AS messages_7d
            FROM communities c
            WHERE c.merged_into_id IS NULL AND c.deleted_at IS NULL %s
        ) a
        WHERE a.posts_7d > 0 OR a.events_30d > 0 OR a.messages_7d > 0
        ON CONFLICT (community_id) DO UPDATE
            SET posts_7d = EXCLUDED.posts_7d, events_30d = EXCLUDED.events_30d,
                messages_7d = EXCLUDED.messages_7d, refreshed_at = EXCLUDED.refreshed_at
        """;

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;

    public CommunityActivityStatsJob(JdbcTemplate jdbc, TransactionTemplate tx) {
        this.jdbc = jdbc;
        this.tx = tx;
    }

    @Scheduled(fixedDelayString = "${asaltamontes.recommendations.stats-refresh-minutes:15}",
            initialDelayString = "1", timeUnit = TimeUnit.MINUTES)
    public void run() {
        try {
            refresh(Instant.now());
        } catch (RuntimeException e) {
            log.error("Community activity stats refresh failed", e);
        }
    }

    /** Takes the clock so the tests do not depend on it. */
    public void refresh(Instant now) {
        LocalDateTime local = LocalDateTime.ofInstant(now, ZoneId.systemDefault());
        Timestamp refreshedAt = Timestamp.valueOf(local.truncatedTo(ChronoUnit.MICROS));
        Timestamp weekAgo = Timestamp.valueOf(local.minusDays(7));
        tx.executeWithoutResult(status -> {
            jdbc.update(UPSERT.formatted(""), refreshedAt, weekAgo, Timestamp.from(now.minus(30, ChronoUnit.DAYS)),
                    Timestamp.from(now.plus(30, ChronoUnit.DAYS)), weekAgo);
            jdbc.update("DELETE FROM community_activity_stats WHERE refreshed_at < ?", refreshedAt);
        });
    }

    /** T66: the same for one community, right after a merge moved the activity of another one into it. */
    public void refreshCommunity(long communityId, Instant now) {
        LocalDateTime local = LocalDateTime.ofInstant(now, ZoneId.systemDefault());
        Timestamp refreshedAt = Timestamp.valueOf(local.truncatedTo(ChronoUnit.MICROS));
        Timestamp weekAgo = Timestamp.valueOf(local.minusDays(7));
        tx.executeWithoutResult(status -> {
            jdbc.update(UPSERT.formatted("AND c.id = ?"), refreshedAt, weekAgo, Timestamp.from(now.minus(30, ChronoUnit.DAYS)),
                    Timestamp.from(now.plus(30, ChronoUnit.DAYS)), weekAgo, communityId);
            jdbc.update("DELETE FROM community_activity_stats WHERE community_id = ? AND refreshed_at < ?", communityId, refreshedAt);
        });
    }
}
