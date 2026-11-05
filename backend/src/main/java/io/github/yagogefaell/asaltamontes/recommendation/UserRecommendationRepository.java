package io.github.yagogefaell.asaltamontes.recommendation;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import io.github.yagogefaell.asaltamontes.auth.service.VerificationProperties;
import io.github.yagogefaell.asaltamontes.user.dto.UserSearchDto;
import io.github.yagogefaell.asaltamontes.user.repository.ActiveAccountSql;

/**
 * Scored users to follow (T32b). Visibility is decided in the query (D-023), never in memory. Candidates first,
 * scoring after: people followed by the people she follows (at most {@code userEdgeLimit} edges), people in her
 * communities (the most followed of each), people in her city (the most followed) and the most followed overall, so
 * that someone without signals still gets something. Private profiles can appear as a card (name and avatar, the
 * same a search shows); nothing of theirs beyond that leaves here.
 */
@Repository
public class UserRecommendationRepository {

    /** A user card and the integer score (0 to 10000) it was ordered by. */
    public record Scored(UserSearchDto user, int score) {}

    private static final String SQL = """
        WITH me AS (
            SELECT COALESCE(lower(btrim(p.city)), '') AS city, p.running_level AS level
            FROM (SELECT 1) one LEFT JOIN user_profiles p ON p.user_id = :user
        ),
        fof AS (
            SELECT e.uid, LEAST(count(*), 5) AS n
            FROM (SELECT t.following_id AS uid
                  FROM user_follow mine JOIN user_follow t ON t.follower_id = mine.following_id
                  WHERE mine.follower_id = :user AND t.following_id <> :user
                  LIMIT :edgeLimit) e
            GROUP BY e.uid
        ),
        mates AS (
            SELECT om.user_account_id AS uid, LEAST(count(*), 3) AS n
            FROM community_members mm
            CROSS JOIN LATERAL (
                SELECT x.user_account_id
                FROM community_members x JOIN user_profiles xp ON xp.user_id = x.user_account_id
                WHERE x.community_id = mm.community_id AND x.status <> 'BANNED' AND x.user_account_id <> :user
                ORDER BY xp.followers_count DESC, x.user_account_id
                LIMIT :perCommunityLimit) om
            WHERE mm.user_account_id = :user AND mm.status <> 'BANNED'
            GROUP BY om.user_account_id
        ),
        local AS (
            SELECT p.user_id AS uid
            FROM user_profiles p CROSS JOIN me
            WHERE me.city <> '' AND lower(btrim(p.city)) = me.city AND p.user_id <> :user
            ORDER BY p.followers_count DESC, p.user_id
            LIMIT :localLimit
        ),
        top AS (
            SELECT p.user_id AS uid FROM user_profiles p WHERE p.user_id <> :user
            ORDER BY p.followers_count DESC, p.user_id LIMIT :candidateLimit
        ),
        candidate_ids AS (
            SELECT uid FROM fof UNION SELECT uid FROM mates UNION SELECT uid FROM local UNION SELECT uid FROM top
        ),
        eligible AS (
            SELECT u.id, u.username, p.full_name, p.profile_picture_url,
                   NOT COALESCE(p.is_public_profile, true) AS private_profile,
                   COALESCE(p.followers_count, 0) AS followers,
                   COALESCE(f.n, 0) AS fof_n, COALESCE(m.n, 0) AS mates_n,
                   CASE WHEN me.city <> '' AND lower(btrim(p.city)) = me.city THEN 1.0 ELSE 0.0 END AS same_city,
                   CASE WHEN me.level IS NOT NULL AND p.running_level = me.level THEN 1.0 ELSE 0.0 END AS same_level
            FROM candidate_ids c
            JOIN users u ON u.id = c.uid
            LEFT JOIN user_profiles p ON p.user_id = u.id
            CROSS JOIN me
            LEFT JOIN fof f ON f.uid = u.id
            LEFT JOIN mates m ON m.uid = u.id
            WHERE u.id <> :user
              AND u.username IS NOT NULL
              AND {active}
              AND (NOT :enforce OR u.is_verified)
              AND NOT EXISTS (SELECT 1 FROM user_follow own WHERE own.follower_id = :user AND own.following_id = u.id)
              AND NOT EXISTS (SELECT 1 FROM follow_requests fr WHERE fr.follower_id = :user AND fr.followed_id = u.id)
              AND NOT EXISTS (SELECT 1 FROM user_blocks b
                              WHERE (b.blocker_id = :user AND b.blocked_id = u.id)
                                 OR (b.blocker_id = u.id AND b.blocked_id = :user))
        ),
        scored AS (
            SELECT e.*,
                   round((
                       :wCircle * e.fof_n / 5.0
                       + :wShared * e.mates_n / 3.0
                       + :wCity * e.same_city
                       + :wLevel * e.same_level
                       + :wFollowers * COALESCE(ln(1 + e.followers) / NULLIF(max(ln(1 + e.followers)) OVER (), 0), 0)
                   ) * 100)::int AS score
            FROM eligible e
        )
        SELECT username, full_name, profile_picture_url, private_profile, score
        FROM scored
        WHERE (NOT :hasCursor OR score < :cursorScore OR (score = :cursorScore AND username < :cursorKey))
        ORDER BY score DESC, username DESC
        LIMIT :limit
        """.replace("{active}", ActiveAccountSql.isActive("u"));

    private final NamedParameterJdbcTemplate jdbc;
    private final RecommendationProperties properties;
    private final VerificationProperties verification;

    public UserRecommendationRepository(NamedParameterJdbcTemplate jdbc, RecommendationProperties properties,
            VerificationProperties verification) {
        this.jdbc = jdbc;
        this.properties = properties;
        this.verification = verification;
    }

    public List<Scored> recommend(Long userId, ScoreCursor cursor, int limit) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("user", userId)
                .addValue("now", Timestamp.valueOf(LocalDateTime.now()))
                .addValue("enforce", verification.isEnforce())
                .addValue("edgeLimit", properties.getUserEdgeLimit())
                .addValue("perCommunityLimit", properties.getUserPerCommunityLimit())
                .addValue("localLimit", properties.getUserLocalLimit())
                .addValue("candidateLimit", properties.getCandidateLimit())
                .addValue("wCircle", properties.getUserCircleWeight())
                .addValue("wShared", properties.getUserSharedCommunitiesWeight())
                .addValue("wCity", properties.getUserCityWeight())
                .addValue("wLevel", properties.getUserLevelWeight())
                .addValue("wFollowers", properties.getUserFollowersWeight())
                .addValue("hasCursor", cursor != null)
                .addValue("cursorScore", cursor == null ? 0 : cursor.score())
                .addValue("cursorKey", cursor == null ? "" : cursor.key())
                .addValue("limit", limit);
        return jdbc.query(SQL, params, (rs, i) -> new Scored(
                // Never one she follows or asked to follow (filtered above); private ones need «Solicitar» (BUG-102)
                new UserSearchDto(rs.getString("username"), rs.getString("full_name"),
                        rs.getString("profile_picture_url"), false, false, rs.getBoolean("private_profile")),
                rs.getInt("score")));
    }
}
