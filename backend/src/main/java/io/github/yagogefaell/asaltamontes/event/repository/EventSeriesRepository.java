package io.github.yagogefaell.asaltamontes.event.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import io.github.yagogefaell.asaltamontes.event.domain.EventSeries;

/** Series of events (T80a) and who joined each one (event_series_members, no entity of its own). */
public interface EventSeriesRepository extends JpaRepository<EventSeries, Long> {

    // Generating, joining, leaving, editing and cancelling a series run one after the other
    @Query(value = "SELECT id FROM event_series WHERE id = :id FOR UPDATE", nativeQuery = true)
    Optional<Long> lockById(@Param("id") Long id);

    /**
     * The row of its community FOR SHARE, before the series lock: a merge or a deletion of the community (which lock it to
     * write) waits for an occurrence being made, or the occurrence waits for them, as when an event is created by hand.
     */
    @Query(value = """
        SELECT c.id FROM communities c JOIN event_series s ON s.community_id = c.id WHERE s.id = :id FOR SHARE OF c
        """, nativeQuery = true)
    Optional<Long> lockCommunityForShare(@Param("id") Long id);

    /** T78 (D-062): her active series that count towards the limit of open events (one each), like her events. */
    @Query("""
        SELECT COUNT(s) FROM EventSeries s LEFT JOIN s.community c
        WHERE s.organizer.id = :userId AND s.cancelledAt IS NULL AND (s.endsOn IS NULL OR s.endsOn >= :today)
          AND (s.hostedByCommunity = false OR c.id IS NULL OR c.verifiedAt IS NULL OR c.deletedAt IS NOT NULL
               OR c.mergedIntoId IS NOT NULL)
        """)
    long countActiveTowardsLimit(@Param("userId") Long userId, @Param("today") java.time.LocalDate today);

    /** The active ones after this id, in id order: the daily job walks them in pages. */
    @Query("SELECT s.id FROM EventSeries s WHERE s.cancelledAt IS NULL AND s.id > :after ORDER BY s.id")
    List<Long> findActiveIdsAfter(@Param("after") Long after, Limit limit);

    @Query("SELECT s.id FROM EventSeries s WHERE s.cancelledAt IS NULL AND s.organizer.id = :userId ORDER BY s.id")
    List<Long> findActiveIdsOrganizedBy(@Param("userId") Long userId);

    @Query("SELECT s.id FROM EventSeries s WHERE s.cancelledAt IS NULL AND s.community.id = :communityId ORDER BY s.id")
    List<Long> findActiveIdsInCommunity(@Param("communityId") Long communityId);

    /** Every active one she organizes in a community, signed by it or not. */
    @Query("SELECT s.id FROM EventSeries s WHERE s.cancelledAt IS NULL AND s.community.id = :communityId AND s.organizer.id = :userId")
    List<Long> findIdsOrganizedInCommunity(@Param("communityId") Long communityId, @Param("userId") Long userId);

    /** Hers in a community, not signed by it: they go with her when she leaves or is expelled, like her events. */
    @Query("""
        SELECT s.id FROM EventSeries s
        WHERE s.cancelledAt IS NULL AND s.community.id = :communityId AND s.organizer.id = :userId
          AND s.hostedByCommunity = false
        ORDER BY s.id
        """)
    List<Long> findActiveOwnIdsInCommunity(@Param("communityId") Long communityId, @Param("userId") Long userId);

    // ---- occurrences ----

    /** Its occurrences that start after this instant, whatever their status, soonest first. */
    @Query("SELECT e.id FROM Event e WHERE e.series.id = :seriesId AND e.startsAt > :now ORDER BY e.startsAt, e.id")
    List<Long> findOccurrenceIdsAfter(@Param("seriesId") Long seriesId, @Param("now") Instant now);

    /** Its published occurrences still to start, soonest first: what joining, leaving, editing or cancelling it touches. */
    @Query("""
        SELECT e.id FROM Event e
        WHERE e.series.id = :seriesId AND e.startsAt > :now
          AND e.status = io.github.yagogefaell.asaltamontes.event.domain.EventStatus.SCHEDULED
        ORDER BY e.startsAt, e.id
        """)
    List<Long> findUpcomingOccurrenceIds(@Param("seriesId") Long seriesId, @Param("now") Instant now);

    @Query("SELECT MAX(e.seriesIndex) FROM Event e WHERE e.series.id = :seriesId")
    Optional<Integer> findMaxIndex(@Param("seriesId") Long seriesId);

    // ---- members ----

    @Query(value = "SELECT EXISTS (SELECT 1 FROM event_series_members WHERE series_id = :seriesId AND user_id = :userId)",
            nativeQuery = true)
    boolean isMember(@Param("seriesId") Long seriesId, @Param("userId") Long userId);

    @Modifying(flushAutomatically = true)
    @Query(value = """
        INSERT INTO event_series_members (series_id, user_id, joined_at) VALUES (:seriesId, :userId, now())
        ON CONFLICT DO NOTHING
        """, nativeQuery = true)
    int addMember(@Param("seriesId") Long seriesId, @Param("userId") Long userId);

    @Modifying(flushAutomatically = true)
    @Query(value = "DELETE FROM event_series_members WHERE series_id = :seriesId AND user_id = :userId", nativeQuery = true)
    int removeMember(@Param("seriesId") Long seriesId, @Param("userId") Long userId);

    /** In order of arrival: the first ones get the places of a new occurrence. */
    @Query(value = "SELECT user_id FROM event_series_members WHERE series_id = :seriesId ORDER BY joined_at, user_id",
            nativeQuery = true)
    List<Long> findMemberIds(@Param("seriesId") Long seriesId);

    @Query(value = "SELECT series_id FROM event_series_members WHERE user_id = :userId", nativeQuery = true)
    List<Long> findIdsWithMember(@Param("userId") Long userId);

    @Query(value = """
        SELECT m.series_id FROM event_series_members m JOIN event_series s ON s.id = m.series_id
        WHERE m.user_id = :userId AND s.community_id = :communityId
        """, nativeQuery = true)
    List<Long> findIdsWithMemberInCommunity(@Param("userId") Long userId, @Param("communityId") Long communityId);

    /** The series one of them organizes and the other joined. */
    @Query(value = """
        SELECT m.series_id FROM event_series_members m JOIN event_series s ON s.id = m.series_id
        WHERE (m.user_id = :a AND s.organizer_id = :b) OR (m.user_id = :b AND s.organizer_id = :a)
        """, nativeQuery = true)
    List<Long> findIdsBetween(@Param("a") Long a, @Param("b") Long b);

    /** Out of a community (expelled, BUG-160, D-078, or by her own will): out of every series in it. */
    @Modifying(flushAutomatically = true)
    @Query(value = """
        DELETE FROM event_series_members m USING event_series s
        WHERE m.series_id = s.id AND s.community_id = :communityId AND m.user_id = :userId
        """, nativeQuery = true)
    int removeMemberFromCommunity(@Param("communityId") Long communityId, @Param("userId") Long userId);

    /**
     * A block between two people (D-038.3): each leaves the series the other organizes, unless she is staff of its
     * community (D-026), who keeps everything of it as with its events.
     */
    @Modifying(flushAutomatically = true)
    @Query(value = """
        DELETE FROM event_series_members m USING event_series s
        WHERE m.series_id = s.id
          AND ((m.user_id = :a AND s.organizer_id = :b) OR (m.user_id = :b AND s.organizer_id = :a))
          AND NOT EXISTS (SELECT 1 FROM community_members cm
                          WHERE cm.community_id = s.community_id AND cm.user_account_id = m.user_id
                            AND cm.status <> 'BANNED' AND cm.role IN ('OWNER', 'MODERATOR'))
        """, nativeQuery = true)
    int removeMembersBetween(@Param("a") Long a, @Param("b") Long b);

    /** Her account is being deleted: she leaves every series. */
    @Modifying(flushAutomatically = true)
    @Query(value = "DELETE FROM event_series_members WHERE user_id = :userId", nativeQuery = true)
    int removeMemberEverywhere(@Param("userId") Long userId);
}
