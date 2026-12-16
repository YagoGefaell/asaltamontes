package io.github.yagogefaell.asaltamontes.event.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import io.github.yagogefaell.asaltamontes.event.domain.Event;

// The filtered listing (T15c) is in EventSearchRepository
public interface EventRepository extends JpaRepository<Event, Long>, EventSearchRepository {

    // The API only knows public ids (D-021); served by the unique index on public_id
    Optional<Event> findByPublicId(UUID publicId);

    // join/leave/promotion of one event run one after the other (T15b): positions and counters stay consistent
    @Query(value = "SELECT id FROM events WHERE id = :id FOR UPDATE", nativeQuery = true)
    Optional<Long> lockById(@Param("id") Long id);

    /**
     * Events she organizes in a community that are not over and are hers, not signed by the community (T57a): what is
     * cancelled when she is expelled or leaves. Same date rule as {@link #findOpenIdsOrganizedBy}.
     */
    @Query("""
        SELECT e.id FROM Event e
        WHERE e.organizer.id = :userId AND e.community.id = :communityId AND e.hostedByCommunity = false
          AND e.status IN (io.github.yagogefaell.asaltamontes.event.domain.EventStatus.SCHEDULED, io.github.yagogefaell.asaltamontes.event.domain.EventStatus.DRAFT)
          AND ((e.endsAt IS NOT NULL AND e.endsAt >= :now) OR (e.endsAt IS NULL AND e.startsAt >= :defaultEndCutoff))
        ORDER BY e.id
        """)
    List<Long> findOpenOwnIdsInCommunity(@Param("communityId") Long communityId, @Param("userId") Long userId,
                                         @Param("now") java.time.Instant now,
                                         @Param("defaultEndCutoff") java.time.Instant defaultEndCutoff);

    /** BUG-152: the events of a community that are not over yet, published or drafts, whoever organizes them. */
    @Query("""
        SELECT e.id FROM Event e
        WHERE e.community.id = :communityId
          AND e.status IN (io.github.yagogefaell.asaltamontes.event.domain.EventStatus.SCHEDULED, io.github.yagogefaell.asaltamontes.event.domain.EventStatus.DRAFT)
          AND ((e.endsAt IS NOT NULL AND e.endsAt >= :now) OR (e.endsAt IS NULL AND e.startsAt >= :defaultEndCutoff))
        ORDER BY e.id
        """)
    List<Long> findOpenIdsInCommunity(@Param("communityId") Long communityId, @Param("now") java.time.Instant now,
                                      @Param("defaultEndCutoff") java.time.Instant defaultEndCutoff);

    /** Events she organizes that are not over: scheduled, and ending (or, without an end, starting) after the given instants (T24c). */
    @Query("""
        SELECT e.id FROM Event e
        WHERE e.organizer.id = :userId AND e.status IN (io.github.yagogefaell.asaltamontes.event.domain.EventStatus.SCHEDULED, io.github.yagogefaell.asaltamontes.event.domain.EventStatus.DRAFT)
          AND ((e.endsAt IS NOT NULL AND e.endsAt >= :now) OR (e.endsAt IS NULL AND e.startsAt >= :defaultEndCutoff))
        ORDER BY e.id
        """)
    List<Long> findOpenIdsOrganizedBy(@Param("userId") Long userId, @Param("now") java.time.Instant now,
                                      @Param("defaultEndCutoff") java.time.Instant defaultEndCutoff);

    /**
     * T78 (D-062): her published events still to come that count towards the limit: not the drafts, and not the ones signed
     * by a verified community. T80a: not the occurrences of a series either: each active series counts as one
     * ({@code EventSeriesRepository#countActiveTowardsLimit}), also while it has none still to start.
     */
    @Query("""
        SELECT COUNT(e) FROM Event e LEFT JOIN e.community c
        WHERE e.organizer.id = :userId AND e.series IS NULL
          AND e.status = io.github.yagogefaell.asaltamontes.event.domain.EventStatus.SCHEDULED
          AND e.startsAt > :now
          AND (e.hostedByCommunity = false OR c.id IS NULL OR c.verifiedAt IS NULL OR c.deletedAt IS NOT NULL
               OR c.mergedIntoId IS NOT NULL)
        """)
    long countOpenTowardsLimit(@Param("userId") Long userId, @Param("now") java.time.Instant now);

    @Query("SELECT e.attendeeCount FROM Event e WHERE e.id = :id")
    int currentAttendeeCount(@Param("id") Long id);

    // Bulk updates do not bump @Version: joining never makes an organizer's edit fail
    @Modifying(flushAutomatically = true)
    @Query("UPDATE Event e SET e.attendeeCount = e.attendeeCount + :delta WHERE e.id = :id")
    int addToAttendeeCount(@Param("id") Long id, @Param("delta") int delta);

    @Query("SELECT e.organizer.id FROM Event e WHERE e.id = :id")
    Optional<Long> findOrganizerId(@Param("id") Long id);

    /** Owner or moderator (not banned) of the event's community: a personal block does not take the event from her (D-026). */
    @Query("""
        SELECT COUNT(m) > 0 FROM Event e, CommunityMember m
        WHERE e.id = :id AND m.community.id = e.community.id AND m.userAccount.id = :userId
          AND m.status <> io.github.yagogefaell.asaltamontes.community.domain.MemberStatus.BANNED
          AND m.role IN (io.github.yagogefaell.asaltamontes.community.domain.CommunityRole.OWNER,
                         io.github.yagogefaell.asaltamontes.community.domain.CommunityRole.MODERATOR)
        """)
    boolean isCommunityStaff(@Param("id") Long id, @Param("userId") Long userId);

    @Query("SELECT e.id FROM Event e WHERE e.publicId = :publicId")
    Optional<Long> findIdByPublicId(@Param("publicId") UUID publicId);

    // What the chat needs to know to decide whether it is still open (T21)
    @Query("SELECT new io.github.yagogefaell.asaltamontes.event.dto.EventTiming(e.status, e.startsAt, e.endsAt) FROM Event e WHERE e.id = :id")
    Optional<io.github.yagogefaell.asaltamontes.event.dto.EventTiming> findTiming(@Param("id") Long id);

    // Same rule as EventService.canView, in one query: public events, her own outside a community, a community she belongs
    // to unbanned, (T72) a FRIENDS event of a friend (mutual follow), or (T72, T94) one she is already in; never one of a
    // community that expelled her (BUG-160, D-078)
    @Query("""
        SELECT COUNT(e) > 0 FROM Event e
        WHERE e.id = :id
          AND (e.status <> io.github.yagogefaell.asaltamontes.event.domain.EventStatus.DRAFT OR e.organizer.id = :userId
               OR EXISTS (SELECT 1 FROM EventAttendee a WHERE a.event.id = e.id AND a.user.id = :userId
                          AND a.status <> io.github.yagogefaell.asaltamontes.event.domain.AttendeeStatus.CANCELLED))
          AND NOT EXISTS (SELECT 1 FROM CommunityMember mb WHERE mb.community.id = e.community.id AND mb.userAccount.id = :userId
                          AND mb.status = io.github.yagogefaell.asaltamontes.community.domain.MemberStatus.BANNED)
          AND (e.visibility = io.github.yagogefaell.asaltamontes.event.domain.EventVisibility.PUBLIC
            OR (e.organizer.id = :userId AND e.community IS NULL)
            OR EXISTS (SELECT 1 FROM CommunityMember m WHERE m.community.id = e.community.id AND m.userAccount.id = :userId
                       AND m.status <> io.github.yagogefaell.asaltamontes.community.domain.MemberStatus.BANNED)
            OR EXISTS (SELECT 1 FROM EventAttendee fa WHERE fa.event.id = e.id AND fa.user.id = :userId
                       AND fa.status <> io.github.yagogefaell.asaltamontes.event.domain.AttendeeStatus.CANCELLED)
            OR (e.visibility = io.github.yagogefaell.asaltamontes.event.domain.EventVisibility.FRIENDS
                AND EXISTS (SELECT 1 FROM UserFollow f1 WHERE f1.follower.id = e.organizer.id AND f1.following.id = :userId)
                AND EXISTS (SELECT 1 FROM UserFollow f2 WHERE f2.follower.id = :userId AND f2.following.id = e.organizer.id))
            OR (e.visibility = io.github.yagogefaell.asaltamontes.event.domain.EventVisibility.FOLLOWERS
                AND EXISTS (SELECT 1 FROM UserFollow f3 WHERE f3.follower.id = :userId AND f3.following.id = e.organizer.id)))
        """)
    boolean canView(@Param("id") Long id, @Param("userId") Long userId);

    /**
     * The next scheduled event of each of these communities, in ONE statement (T31c). A tie on the start time returns
     * several rows for a community; the caller keeps the first. The caller has already checked she is a member, so
     * both visibilities may be shown.
     */
    @Query("""
        SELECT new io.github.yagogefaell.asaltamontes.event.repository.EventRepository$NextEventRow(
            e.community.id, e.publicId, e.title, e.startsAt, e.timezone)
        FROM Event e
        WHERE e.community.id IN :communityIds
          AND e.status = io.github.yagogefaell.asaltamontes.event.domain.EventStatus.SCHEDULED
          AND e.startsAt > :now
          AND e.startsAt = (SELECT MIN(e2.startsAt) FROM Event e2
                            WHERE e2.community.id = e.community.id
                              AND e2.status = io.github.yagogefaell.asaltamontes.event.domain.EventStatus.SCHEDULED
                              AND e2.startsAt > :now)
        ORDER BY e.startsAt, e.id
        """)
    List<NextEventRow> findNextEventsOf(@Param("communityIds") java.util.Collection<Long> communityIds,
                                        @Param("now") java.time.Instant now);

    record NextEventRow(Long communityInternalId, UUID id, String title, java.time.Instant startsAt, String timezone) {
    }

    // The start moved: the reminders of the new date are still to be sent (T21). Native: the columns are not mapped,
    // so saving the entity never touches them and this does not bump @Version.
    @Modifying(flushAutomatically = true)
    @Query(value = "UPDATE events SET reminder_24h_sent_at = NULL, reminder_2h_sent_at = NULL WHERE id = :id", nativeQuery = true)
    int resetReminders(@Param("id") Long id);

    // T79a: the start moved to the future, so it has not been celebrated yet; marks about the old date are dropped
    @Modifying(flushAutomatically = true)
    @Query(value = """
        WITH reset AS (UPDATE events SET celebrated_at = NULL WHERE id = :id AND celebrated_at IS NOT NULL RETURNING id)
        UPDATE event_attendees SET attended = NULL, attended_source = NULL, attended_at = NULL
        WHERE event_id IN (SELECT id FROM reset) AND attended IS NOT NULL
        """, nativeQuery = true)
    int resetCelebration(@Param("id") Long id);

    // T94: the setting of the community changed; its future events (published or drafts) follow it, except those with a
    // visibility chosen on purpose (T95). The version goes up (BUG-155): an edit that loaded the event before fails with
    // a 409 instead of writing the old visibility back
    @Modifying(flushAutomatically = true)
    @Query(value = """
        UPDATE events SET visibility = :visibility, version = version + 1
        WHERE community_id = :communityId AND status IN ('SCHEDULED', 'DRAFT') AND starts_at > :now AND visibility <> :visibility
          AND NOT visibility_custom
        """, nativeQuery = true)
    int setFutureVisibilityOfCommunity(@Param("communityId") Long communityId, @Param("visibility") String visibility,
                                       @Param("now") java.time.Instant now);

    // T94: her setting changed; her future personal events (outside a community) follow it, except the chosen ones (T95)
    @Modifying(flushAutomatically = true)
    @Query(value = """
        UPDATE events SET visibility = :visibility, version = version + 1
        WHERE organizer_id = :userId AND community_id IS NULL AND status IN ('SCHEDULED', 'DRAFT') AND starts_at > :now
          AND visibility <> :visibility AND NOT visibility_custom
        """, nativeQuery = true)
    int setFuturePersonalVisibility(@Param("userId") Long userId, @Param("visibility") String visibility,
                                    @Param("now") java.time.Instant now);

    /**
     * T89a: candidates for «Próxima» on the memory card: published public events of the series (or, with
     * {@code seriesId} null, of the community) that start after {@code now}, soonest first. The caller keeps only those
     * whose public link works ({@code PublicEventService.isPublic}).
     */
    @Query("""
        SELECT e FROM Event e JOIN FETCH e.organizer
        WHERE e.id <> :excludeId
          AND e.status = io.github.yagogefaell.asaltamontes.event.domain.EventStatus.SCHEDULED
          AND e.visibility = io.github.yagogefaell.asaltamontes.event.domain.EventVisibility.PUBLIC
          AND e.startsAt > :now
          AND ((:seriesId IS NOT NULL AND e.series.id = :seriesId)
               OR (:seriesId IS NULL AND e.community.id = :communityId))
        ORDER BY e.startsAt ASC, e.id ASC
        """)
    List<Event> findNextPublic(@Param("excludeId") Long excludeId, @Param("seriesId") Long seriesId,
                               @Param("communityId") Long communityId, @Param("now") java.time.Instant now,
                               org.springframework.data.domain.Limit limit);
}
