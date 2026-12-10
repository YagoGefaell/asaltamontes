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
            SELECT COALESCE(lower(btrim(p.city)), '') AS city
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
        follows_me AS (
            -- T32f: she follows me and I do not follow her back (the ones I follow are filtered out below)
            -- The ones I already follow are left out before the cap, or a very followed user could get none
            SELECT f.follower_id AS uid FROM user_follow f
            WHERE f.following_id = :user
              AND NOT EXISTS (SELECT 1 FROM user_follow own WHERE own.follower_id = :user AND own.following_id = f.follower_id)
            ORDER BY f.follower_id
            LIMIT :edgeLimit
        ),
        events_together AS (
            -- T32f: going to the same quedadas, past (since :since) or coming; cancelled ones do not count. Only quedadas
            -- she can see NOW (the rule of EventService.canView: a live organizer, public or her community, and never one of a
            -- community that expelled her), so a recommendation never tells who goes to one closed to her. «Solo amigas» ones (T72) are
            -- left out, stricter than canView (which lets her see the ones she is in). Capped like fof.
            SELECT e.uid, LEAST(count(*), 3) AS n
            FROM (SELECT o.user_id AS uid
                  FROM event_attendees mine
                  JOIN events ev ON ev.id = mine.event_id AND ev.status = 'SCHEDULED' AND ev.starts_at >= :since
                  JOIN users org ON org.id = ev.organizer_id AND org.deletion_requested_at IS NULL AND org.deleted_at IS NULL
                  JOIN event_attendees o ON o.event_id = mine.event_id AND o.user_id <> :user AND o.status = 'GOING'
                  WHERE mine.user_id = :user AND mine.status = 'GOING'
                    AND (ev.visibility = 'PUBLIC'
                         OR EXISTS (SELECT 1 FROM community_members cm
                                    WHERE cm.community_id = ev.community_id AND cm.user_account_id = :user
                                      AND cm.status <> 'BANNED'))
                    -- BUG-160 (D-078): none of a community that expelled her, the public ones included
                    AND NOT EXISTS (SELECT 1 FROM community_members cb
                                    WHERE cb.community_id = ev.community_id AND cb.user_account_id = :user
                                      AND cb.status = 'BANNED')
                  LIMIT :edgeLimit) e
            GROUP BY e.uid
        ),
        interactions AS (
            -- T32f: her likes and comments since :since on PROFILE posts only: a community post is signed by the
            -- community (D-032), so its author must never come out of it
            SELECT x.uid, LEAST(count(*), 5) AS n
            FROM (
                SELECT p.author_id AS uid FROM post_likes l JOIN posts p ON p.id = l.post_id
                WHERE l.user_id = :user AND l.created_at >= :since AND p.community_id IS NULL AND p.deleted_at IS NULL
                UNION ALL
                SELECT p.author_id FROM post_comments cm JOIN posts p ON p.id = cm.post_id
                WHERE cm.author_id = :user AND cm.created_at >= :since AND cm.deleted_at IS NULL
                  AND p.community_id IS NULL AND p.deleted_at IS NULL
            ) x
            WHERE x.uid <> :user
            GROUP BY x.uid
        ),
        candidate_ids AS (
            SELECT uid FROM fof UNION SELECT uid FROM mates UNION SELECT uid FROM local UNION SELECT uid FROM top
            UNION SELECT uid FROM follows_me UNION SELECT uid FROM events_together UNION SELECT uid FROM interactions
        ),
        eligible AS (
            SELECT u.id, u.username, p.full_name, p.profile_picture_url,
                   NOT COALESCE(p.is_public_profile, true) AS private_profile,
                   (u.verified_at IS NOT NULL) AS verified,
                   COALESCE(p.followers_count, 0) AS followers,
                   COALESCE(f.n, 0) AS fof_n, COALESCE(m.n, 0) AS mates_n,
                   CASE WHEN fm.uid IS NOT NULL THEN 1.0 ELSE 0.0 END AS follows_me,
                   COALESCE(et.n, 0) AS events_n, COALESCE(it.n, 0) AS interactions_n,
                   CASE WHEN me.city <> '' AND lower(btrim(p.city)) = me.city THEN 1.0 ELSE 0.0 END AS same_city
            FROM candidate_ids c
            JOIN users u ON u.id = c.uid
            LEFT JOIN user_profiles p ON p.user_id = u.id
            CROSS JOIN me
            LEFT JOIN fof f ON f.uid = u.id
            LEFT JOIN mates m ON m.uid = u.id
            LEFT JOIN follows_me fm ON fm.uid = u.id
            LEFT JOIN events_together et ON et.uid = u.id
            LEFT JOIN interactions it ON it.uid = u.id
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
                       + :wFollowers * COALESCE(ln(1 + e.followers) / NULLIF(max(ln(1 + e.followers)) OVER (), 0), 0)
                       + :wFollowsMe * e.follows_me
                       + :wEvents * e.events_n / 3.0
                       + :wInteraction * e.interactions_n / 5.0
                   ) * 100)::int AS score
            FROM eligible e
        )
        SELECT username, full_name, profile_picture_url, private_profile, verified, score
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
                .addValue("wFollowers", properties.getUserFollowersWeight())
                .addValue("wFollowsMe", properties.getUserFollowsMeWeight())
                .addValue("wEvents", properties.getUserEventsTogetherWeight())
                .addValue("wInteraction", properties.getUserInteractionWeight())
                .addValue("since", Timestamp.valueOf(LocalDateTime.now().minusDays(properties.getBehaviourWindowDays())))
                .addValue("hasCursor", cursor != null)
                .addValue("cursorScore", cursor == null ? 0 : cursor.score())
                .addValue("cursorKey", cursor == null ? "" : cursor.key())
                .addValue("limit", limit);
        return jdbc.query(SQL, params, (rs, i) -> new Scored(
                // Never one she follows or asked to follow (filtered above); private ones need «Solicitar» (BUG-102)
                new UserSearchDto(rs.getString("username"), rs.getString("full_name"),
                        rs.getString("profile_picture_url"), false, false, rs.getBoolean("private_profile"),
                        rs.getBoolean("verified")),
                rs.getInt("score")));
    }
}
