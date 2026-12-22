package io.github.yagogefaell.asaltamontes.recommendation;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import io.github.yagogefaell.asaltamontes.user.repository.ActiveAccountSql;

/**
 * Explorar ordered by a score for each user (T32d) instead of by date. Candidates: the most recent photo posts she can
 * discover (public communities she has no membership in, public profiles she does not follow, no block either way,
 * not hers). Score: recency in a window of days, popularity (likes + 2 x comments, in log, relative to the most popular
 * candidate), same city as the community or the author, and likes from people she follows. Only the ordering is
 * decided here: PostQueryRepository loads the rows with the usual visibility rules (one place for them).
 */
@Repository
public class ExploreRecommendationRepository {

    /** A post (internal id, for the second query) and the score it was ordered by. */
    public record Scored(Long postId, UUID publicId, int score) {}

    private static final String SQL = """
        WITH me AS (
            SELECT COALESCE(lower(btrim((SELECT city FROM user_profiles WHERE user_id = :user))), '') AS city
        ),
        recent AS (
            SELECT p.id, p.public_id, p.created_at, p.like_count, p.comment_count,
                   lower(btrim(COALESCE(c.city, pr.city))) AS place
            FROM posts p
            JOIN users u ON u.id = p.author_id
            LEFT JOIN user_profiles pr ON pr.user_id = p.author_id
            LEFT JOIN communities c ON c.id = p.community_id
            WHERE p.deleted_at IS NULL
              AND {active}
              AND EXISTS (SELECT 1 FROM post_media pm WHERE pm.post_id = p.id AND pm.media_id IS NOT NULL)
              AND p.author_id <> :user
              AND (
                  (p.community_id IS NOT NULL AND c.visibility = 'PUBLIC'
                   AND NOT EXISTS (SELECT 1 FROM community_members m
                                   WHERE m.community_id = p.community_id AND m.user_account_id = :user))
                  OR (p.community_id IS NULL AND pr.is_public_profile = true
                      AND NOT EXISTS (SELECT 1 FROM user_follow f WHERE f.follower_id = :user AND f.following_id = p.author_id)
                      AND NOT EXISTS (SELECT 1 FROM user_blocks b
                                      WHERE (b.blocker_id = :user AND b.blocked_id = p.author_id)
                                         OR (b.blocker_id = p.author_id AND b.blocked_id = :user))))
            ORDER BY p.created_at DESC, p.public_id DESC
            LIMIT :candidateLimit
        ),
        circle AS (
            SELECT l.post_id, LEAST(count(*), 5) AS n
            FROM post_likes l
            JOIN user_follow f ON f.following_id = l.user_id AND f.follower_id = :user
            WHERE l.post_id IN (SELECT id FROM recent)
            GROUP BY l.post_id
        ),
        scored AS (
            SELECT r.id, r.public_id,
                   round((
                       :wRecency * GREATEST(0, 1 - EXTRACT(EPOCH FROM (:now - r.created_at)) / (:recencyDays * 86400.0))
                       + :wPopularity * COALESCE(ln(1 + r.like_count + 2 * r.comment_count)
                                                 / NULLIF(max(ln(1 + r.like_count + 2 * r.comment_count)) OVER (), 0), 0)
                       + :wProximity * CASE WHEN me.city <> '' AND r.place = me.city THEN 1.0 ELSE 0.0 END
                       + :wCircle * COALESCE(ci.n, 0) / 5.0
                   ) * 100)::int AS score
            FROM recent r
            CROSS JOIN me
            LEFT JOIN circle ci ON ci.post_id = r.id
        )
        SELECT id, public_id, score
        FROM scored
        WHERE (NOT :hasCursor OR score < :cursorScore OR (score = :cursorScore AND public_id < :cursorId))
        ORDER BY score DESC, public_id DESC
        LIMIT :limit
        """.replace("{active}", ActiveAccountSql.isActive("u"));

    private final NamedParameterJdbcTemplate jdbc;
    private final RecommendationProperties properties;

    public ExploreRecommendationRepository(NamedParameterJdbcTemplate jdbc, RecommendationProperties properties) {
        this.jdbc = jdbc;
        this.properties = properties;
    }

    public List<Scored> recommend(Long userId, ScoreCursor cursor, int limit) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("user", userId)
                .addValue("now", Timestamp.valueOf(LocalDateTime.now()))
                .addValue("candidateLimit", properties.getExploreCandidateLimit())
                .addValue("recencyDays", properties.getExploreRecencyDays())
                .addValue("wRecency", properties.getExploreRecencyWeight())
                .addValue("wPopularity", properties.getExplorePopularityWeight())
                .addValue("wProximity", properties.getExploreProximityWeight())
                .addValue("wCircle", properties.getExploreCircleWeight())
                .addValue("hasCursor", cursor != null)
                .addValue("cursorScore", cursor == null ? 0 : cursor.score())
                .addValue("cursorId", cursor == null ? new UUID(0, 0) : UUID.fromString(cursor.key()))
                .addValue("limit", limit);
        return jdbc.query(SQL, params, (rs, i) -> new Scored(rs.getLong("id"), rs.getObject("public_id", UUID.class), rs.getInt("score")));
    }
}
