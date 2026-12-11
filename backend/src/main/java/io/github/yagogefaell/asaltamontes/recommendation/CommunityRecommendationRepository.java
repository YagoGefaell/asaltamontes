package io.github.yagogefaell.asaltamontes.recommendation;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import io.github.yagogefaell.asaltamontes.community.domain.CommunityVisibility;
import io.github.yagogefaell.asaltamontes.community.dto.CommunitySearchDto;
import io.github.yagogefaell.asaltamontes.user.repository.ActiveAccountSql;

/**
 * Scored candidate communities for one user (T32a). Everything, visibility included, is decided in the query (D-023),
 * never by filtering in memory. Candidates first, scoring after: only public communities she has no relation with,
 * and of those only the local ones, the ones with people she follows and the top N by activity and by size.
 */
@Repository
public class CommunityRecommendationRepository {

    /** A community and the integer score (0 to 10000) it was ordered by. */
    public record Scored(CommunitySearchDto community, int score) {}

    private static final String SQL = """
        WITH me AS (
            SELECT COALESCE(lower(btrim(p.city)), '') AS city, p.home_lat::float8 AS lat, p.home_lng::float8 AS lng
            FROM (SELECT 1) one LEFT JOIN user_profiles p ON p.user_id = :user
        ),
        my_provinces AS (
            SELECT DISTINCT lower(c.province) AS province
            FROM community_members m JOIN communities c ON c.id = m.community_id
            WHERE m.user_account_id = :user AND m.status <> 'BANNED' AND c.province IS NOT NULL
        ),
        circle AS (
            SELECT m.community_id, LEAST(count(*), 5) AS n
            FROM user_follow f
            JOIN community_members m ON m.user_account_id = f.following_id AND m.status <> 'BANNED'
            WHERE f.follower_id = :user
            GROUP BY m.community_id
        ),
        went AS (
            -- T32g: communities of the quedadas she went to (or goes to) since :since
            SELECT ev.community_id, LEAST(count(*), 3) AS n
            FROM event_attendees a JOIN events ev ON ev.id = a.event_id
            WHERE a.user_id = :user AND a.status = 'GOING' AND ev.status = 'SCHEDULED' AND ev.starts_at >= :since
              AND ev.community_id IS NOT NULL
            GROUP BY ev.community_id
        ),
        my_types AS (
            -- T32g: the kinds of quedada she goes to (MEETUP, TRAINING, RACE, TRIP)
            SELECT DISTINCT ev.type
            FROM event_attendees a JOIN events ev ON ev.id = a.event_id
            WHERE a.user_id = :user AND a.status = 'GOING' AND ev.starts_at >= :since
        ),
        liked AS (
            -- T32g: her likes and comments since :since on posts of the community
            SELECT x.community_id, LEAST(count(*), 5) AS n
            FROM (
                SELECT p.community_id FROM post_likes l JOIN posts p ON p.id = l.post_id
                WHERE l.user_id = :user AND l.created_at >= :since AND p.community_id IS NOT NULL AND p.deleted_at IS NULL
                UNION ALL
                SELECT p.community_id FROM post_comments cm JOIN posts p ON p.id = cm.post_id
                WHERE cm.author_id = :user AND cm.created_at >= :since AND cm.deleted_at IS NULL
                  AND p.community_id IS NOT NULL AND p.deleted_at IS NULL
            ) x
            GROUP BY x.community_id
        ),
        eligible AS (
            SELECT c.id, c.public_id, c.name, c.slug, c.image_url, c.member_count, c.visibility, c.city, c.province,
                   (c.verified_at IS NOT NULL) AS verified,
                   COALESCE(s.posts_7d, 0) * 2 + COALESCE(s.events_30d, 0) * 3 + COALESCE(s.messages_7d, 0) / 20.0 AS raw_activity,
                   CASE
                       WHEN me.city <> '' AND lower(c.city) = me.city THEN 1.0
                       -- D-081: the place of the community near the centre of her zone
                       WHEN me.lat IS NOT NULL AND c.latitude IS NOT NULL
                            AND 2 * 6371.0 * asin(least(1.0, sqrt(
                                    power(sin(radians(c.latitude - me.lat) / 2), 2)
                                    + cos(radians(me.lat)) * cos(radians(c.latitude))
                                      * power(sin(radians(c.longitude - me.lng) / 2), 2)))) <= :nearKm THEN 1.0
                       WHEN lower(c.province) IN (SELECT province FROM my_provinces)
                            OR (me.city <> '' AND lower(c.province) = me.city) THEN 0.4
                       ELSE 0.0
                   END AS proximity,
                   COALESCE(ci.n, 0) AS circle_n,
                   COALESCE(w.n, 0) AS went_n,
                   COALESCE(li.n, 0) AS liked_n
            FROM communities c
            CROSS JOIN me
            LEFT JOIN community_activity_stats s ON s.community_id = c.id
            LEFT JOIN circle ci ON ci.community_id = c.id
            LEFT JOIN went w ON w.community_id = c.id
            LEFT JOIN liked li ON li.community_id = c.id
            WHERE c.visibility = 'PUBLIC'
              AND c.merged_into_id IS NULL AND c.deleted_at IS NULL
              -- T82 (D-081): with a place (in a zone or not) or, the old ones without place, with the zone of their name
              AND (c.zone_id IS NOT NULL OR c.latitude IS NOT NULL)
              AND NOT EXISTS (SELECT 1 FROM community_members m WHERE m.community_id = c.id AND m.user_account_id = :user)
              AND NOT EXISTS (SELECT 1 FROM community_join_requests r WHERE r.community_id = c.id AND r.user_id = :user)
              AND NOT EXISTS (
                  SELECT 1 FROM community_members om JOIN users o ON o.id = om.user_account_id
                  WHERE om.community_id = c.id AND om.role = 'OWNER'
                    AND (NOT {ownerActive}
                         OR EXISTS (SELECT 1 FROM user_blocks b
                                    WHERE (b.blocker_id = :user AND b.blocked_id = o.id)
                                       OR (b.blocker_id = o.id AND b.blocked_id = :user))))
        ),
        ranked AS (
            SELECT e.*,
                   row_number() OVER (ORDER BY e.raw_activity DESC, e.member_count DESC, e.public_id DESC) AS by_activity,
                   row_number() OVER (ORDER BY e.member_count DESC, e.public_id DESC) AS by_size
            FROM eligible e
        ),
        candidates AS (
            SELECT * FROM ranked
            WHERE proximity > 0 OR circle_n > 0 OR went_n > 0 OR liked_n > 0
               OR by_activity <= :candidateLimit OR by_size <= :candidateLimit
        ),
        scored AS (
            SELECT k.*,
                   round((
                       :wProximity * k.proximity
                       + :wActivity * COALESCE(ln(1 + k.raw_activity) / NULLIF(max(ln(1 + k.raw_activity)) OVER (), 0), 0)
                       + :wCircle * k.circle_n / 5.0
                       + :wSize * COALESCE(ln(1 + k.member_count) / NULLIF(max(ln(1 + k.member_count)) OVER (), 0), 0)
                             * CASE WHEN k.raw_activity > 0 THEN 1.0 ELSE 0.2 END
                       + :wWent * k.went_n / 3.0
                       + :wAffinity * CASE WHEN st.type_match THEN 1.0 ELSE 0.0 END
                       + :wVerified * CASE WHEN k.verified THEN 1.0 ELSE 0.0 END
                       + :wInteraction * k.liked_n / 5.0
                   ) * 100)::int AS score
            FROM candidates k
            -- T32g: does the community run the kind of quedada she does? Its quedadas since :since
            LEFT JOIN LATERAL (
                SELECT COALESCE(bool_or(ev.type IN (SELECT type FROM my_types)), false) AS type_match
                FROM events ev
                WHERE ev.community_id = k.id AND ev.status = 'SCHEDULED' AND ev.starts_at >= :since
            ) st ON true
        )
        SELECT public_id, name, slug, image_url, member_count, visibility, city, province, verified, score
        FROM scored
        WHERE (NOT :hasCursor OR score < :cursorScore OR (score = :cursorScore AND public_id < :cursorId))
        ORDER BY score DESC, public_id DESC
        LIMIT :limit
        """.replace("{ownerActive}", ActiveAccountSql.isActive("o"));

    private final NamedParameterJdbcTemplate jdbc;
    private final RecommendationProperties properties;

    /** D-081: the same distance as the communities offered while creating one. */
    private final double nearbyKm;

    public CommunityRecommendationRepository(NamedParameterJdbcTemplate jdbc, RecommendationProperties properties,
                                             @Value("${asaltamontes.community.nearby-km:20}") double nearbyKm) {
        this.jdbc = jdbc;
        this.properties = properties;
        this.nearbyKm = nearbyKm;
    }

    public List<Scored> recommend(Long userId, ScoreCursor cursor, int limit) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("user", userId)
                .addValue("now", Timestamp.valueOf(LocalDateTime.now()))
                .addValue("candidateLimit", properties.getCandidateLimit())
                .addValue("nearKm", nearbyKm)
                .addValue("wProximity", properties.getCommunityProximityWeight())
                .addValue("wActivity", properties.getCommunityActivityWeight())
                .addValue("wCircle", properties.getCommunityCircleWeight())
                .addValue("wSize", properties.getCommunitySizeWeight())
                .addValue("wWent", properties.getCommunityWentWeight())
                .addValue("wAffinity", properties.getCommunityAffinityWeight())
                .addValue("wVerified", properties.getCommunityVerifiedWeight())
                .addValue("wInteraction", properties.getCommunityInteractionWeight())
                .addValue("since", Timestamp.valueOf(LocalDateTime.now().minusDays(properties.getCommunityBehaviourWindowDays())))
                .addValue("hasCursor", cursor != null)
                .addValue("cursorScore", cursor == null ? 0 : cursor.score())
                .addValue("cursorId", cursor == null ? new UUID(0, 0) : UUID.fromString(cursor.key()))
                .addValue("limit", limit);
        return jdbc.query(SQL, params, (rs, i) -> new Scored(
                new CommunitySearchDto(
                        rs.getObject("public_id", UUID.class),
                        rs.getString("name"),
                        rs.getString("slug"),
                        rs.getString("image_url"),
                        null,
                        rs.getLong("member_count"),
                        CommunityVisibility.valueOf(rs.getString("visibility")),
                        rs.getString("city"),
                        rs.getString("province"),
                        rs.getBoolean("verified")),
                rs.getInt("score")));
    }
}
