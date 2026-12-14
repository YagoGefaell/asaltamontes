package io.github.yagogefaell.asaltamontes.event.repository;

import java.util.List;
import io.github.yagogefaell.asaltamontes.user.repository.ActiveAccount;
import java.util.Optional;

import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import io.github.yagogefaell.asaltamontes.event.domain.AttendeeStatus;
import io.github.yagogefaell.asaltamontes.event.domain.EventAttendee;
import io.github.yagogefaell.asaltamontes.event.dto.EventAttendeeDto;

public interface EventAttendeeRepository extends JpaRepository<EventAttendee, Long> {

    @Query("SELECT a.status FROM EventAttendee a WHERE a.event.id = :eventId AND a.user.id = :userId")
    Optional<AttendeeStatus> findStatus(@Param("eventId") Long eventId, @Param("userId") Long userId);

    @Query("SELECT a.user.id FROM EventAttendee a WHERE a.event.id = :eventId AND a.status IN :statuses")
    List<Long> findUserIdsByStatuses(@Param("eventId") Long eventId, @Param("statuses") java.util.Collection<AttendeeStatus> statuses);

    Optional<EventAttendee> findByEventIdAndUserId(Long eventId, Long userId);

    /**
     * T79c: the celebrated events she was going to and has not answered yet, still open to answer (celebrated after
     * {@code since}) and not cancelled, the most recent first. The caller checks she can still see each one.
     */
    @Query("""
        SELECT a.event.id FROM EventAttendee a
        WHERE a.user.id = :userId AND a.status = io.github.yagogefaell.asaltamontes.event.domain.AttendeeStatus.GOING AND a.attended IS NULL
          AND a.event.celebratedAt IS NOT NULL AND a.event.celebratedAt > :since
          AND a.event.status <> io.github.yagogefaell.asaltamontes.event.domain.EventStatus.CANCELLED
        ORDER BY a.event.celebratedAt DESC, a.event.id DESC
        """)
    List<Long> findPendingAttendance(@Param("userId") Long userId, @Param("since") java.time.Instant since,
                                     org.springframework.data.domain.Limit limit);

    // T79a: «N fueron», only confirmed attendances (D-063.4) of people still going, active accounts only (like attendeeCount)
    @Query("SELECT COUNT(a) FROM EventAttendee a JOIN a.user u WHERE a.event.id = :eventId AND a.attended = true"
            + " AND a.status = io.github.yagogefaell.asaltamontes.event.domain.AttendeeStatus.GOING AND" + ActiveAccount.U)
    int countAttended(@Param("eventId") Long eventId);

    // Her own answer, read from the database (the marks below are bulk updates that bypass the loaded entity)
    @Query("SELECT a.attended FROM EventAttendee a WHERE a.event.id = :eventId AND a.user.id = :userId")
    Optional<Boolean> findAttended(@Param("eventId") Long eventId, @Param("userId") Long userId);

    /**
     * T79a: her own «¿Fuiste?», in one conditional statement: only while she is going and the organizer has not marked
     * her, so neither a concurrent leave nor a concurrent mark of the organizer is overwritten (no lost update).
     */
    @Modifying(flushAutomatically = true)
    @Query("""
        UPDATE EventAttendee a SET a.attended = :attended, a.attendedAt = :now,
            a.attendedSource = io.github.yagogefaell.asaltamontes.event.domain.AttendanceSource.SELF
        WHERE a.event.id = :eventId AND a.user.id = :userId
          AND a.status = io.github.yagogefaell.asaltamontes.event.domain.AttendeeStatus.GOING
          AND (a.attendedSource IS NULL OR a.attendedSource <> io.github.yagogefaell.asaltamontes.event.domain.AttendanceSource.ORGANIZER)
        """)
    int markOwnAttendance(@Param("eventId") Long eventId, @Param("userId") Long userId,
                          @Param("attended") boolean attended, @Param("now") java.time.Instant now);

    /** T79a: the organizer's mark (wins over hers), only on someone going, in one conditional statement. */
    @Modifying(flushAutomatically = true)
    @Query("""
        UPDATE EventAttendee a SET a.attended = :attended, a.attendedAt = :now,
            a.attendedSource = io.github.yagogefaell.asaltamontes.event.domain.AttendanceSource.ORGANIZER
        WHERE a.event.id = :eventId AND a.user.id = :userId
          AND a.status = io.github.yagogefaell.asaltamontes.event.domain.AttendeeStatus.GOING
        """)
    int markAttendanceAsOrganizer(@Param("eventId") Long eventId, @Param("userId") Long userId,
                                  @Param("attended") boolean attended, @Param("now") java.time.Instant now);

    @Query("SELECT COALESCE(MAX(a.waitlistPosition), 0) FROM EventAttendee a WHERE a.event.id = :eventId AND a.status = :status")
    int maxWaitlistPosition(@Param("eventId") Long eventId, @Param("status") AttendeeStatus status);

    @Query("""
        SELECT a FROM EventAttendee a
        WHERE a.event.id = :eventId AND a.status = io.github.yagogefaell.asaltamontes.event.domain.AttendeeStatus.WAITLIST
        ORDER BY a.waitlistPosition ASC
        """)
    List<EventAttendee> findWaitlist(@Param("eventId") Long eventId, Limit limit);

    // Close the gap left by someone who left the waitlist or was promoted
    @Modifying(flushAutomatically = true)
    @Query("""
        UPDATE EventAttendee a SET a.waitlistPosition = a.waitlistPosition - 1
        WHERE a.event.id = :eventId
          AND a.status = io.github.yagogefaell.asaltamontes.event.domain.AttendeeStatus.WAITLIST
          AND a.waitlistPosition > :position
        """)
    int shiftWaitlistAfter(@Param("eventId") Long eventId, @Param("position") int position);

    /**
     * T87a (D-067.1): she has been to an event before, other than {@code :eventId}: going to one that is published and
     * already started, unless it was confirmed she did not go. An unconfirmed one counts, so those who went before
     * «¿Fuiste?» existed (T79) are not taken for newcomers. Correlated on {@code u} (the user) and {@code :eventId}.
     */
    String EXPERIENCE = """
            SELECT 1 FROM EventAttendee px
            WHERE px.user.id = u.id AND px.event.id <> :eventId
              AND px.status = io.github.yagogefaell.asaltamontes.event.domain.AttendeeStatus.GOING
              AND px.event.status = io.github.yagogefaell.asaltamontes.event.domain.EventStatus.SCHEDULED
              AND px.event.startsAt < CURRENT_TIMESTAMP
              AND (px.attended IS NULL OR px.attended = true)
            """;

    /** T87a: whether joining {@code eventId} is her first event (see {@link #EXPERIENCE}). */
    @Query("SELECT CASE WHEN EXISTS (" + EXPERIENCE + ") THEN false ELSE true END FROM UserAccount u WHERE u.id = :userId")
    boolean isFirstEvent(@Param("userId") Long userId, @Param("eventId") Long eventId);

    @Query(value = """
        SELECT new io.github.yagogefaell.asaltamontes.event.dto.EventAttendeeDto(
            u.username, p.fullName, p.profilePictureUrl, a.status, a.waitlistPosition, a.joinedAt, a.attended,
            CASE WHEN u.id = a.event.organizer.id OR EXISTS (""" + EXPERIENCE + """
            ) THEN false ELSE true END
        )
        FROM EventAttendee a JOIN a.user u LEFT JOIN u.profile p
        WHERE a.event.id = :eventId AND a.status = :status
          AND """ + ActiveAccount.U + """
          AND (u.id = :currentUserId OR NOT EXISTS (
              SELECT 1 FROM UserBlock bl
              WHERE (bl.blocker.id = :currentUserId AND bl.blocked.id = u.id)
                 OR (bl.blocked.id = :currentUserId AND bl.blocker.id = u.id)
          ))
        ORDER BY a.waitlistPosition ASC NULLS FIRST, a.joinedAt ASC, a.id ASC
        """,
        countQuery = """
        SELECT COUNT(a) FROM EventAttendee a JOIN a.user u
        WHERE a.event.id = :eventId AND a.status = :status
          AND """ + ActiveAccount.U + """
          AND (u.id = :currentUserId OR NOT EXISTS (
              SELECT 1 FROM UserBlock bl
              WHERE (bl.blocker.id = :currentUserId AND bl.blocked.id = u.id)
                 OR (bl.blocked.id = :currentUserId AND bl.blocker.id = u.id)
          ))
        """)
    Page<EventAttendeeDto> findAttendees(@Param("eventId") Long eventId, @Param("status") AttendeeStatus status,
                                         @Param("currentUserId") Long currentUserId, Pageable pageable);

    /** Events not over that she attends or waits for, not organized by her (T24c). Same date rule as {@code EventRepository#findOpenIdsOrganizedBy}. */
    @Query("""
        SELECT a.event.id FROM EventAttendee a
        WHERE a.user.id = :userId AND a.status <> io.github.yagogefaell.asaltamontes.event.domain.AttendeeStatus.CANCELLED
          AND a.event.status IN (io.github.yagogefaell.asaltamontes.event.domain.EventStatus.SCHEDULED, io.github.yagogefaell.asaltamontes.event.domain.EventStatus.DRAFT)
          AND a.event.organizer.id <> :userId
          AND ((a.event.endsAt IS NOT NULL AND a.event.endsAt >= :now) OR (a.event.endsAt IS NULL AND a.event.startsAt >= :defaultEndCutoff))
        ORDER BY a.event.id
        """)
    List<Long> findOpenEventIdsOf(@Param("userId") Long userId, @Param("now") java.time.Instant now,
                                  @Param("defaultEndCutoff") java.time.Instant defaultEndCutoff);

    // Members-only events of a community that she is in (going, waiting or maybe), not organized by her and not cancelled;
    // with allVisibilities (she was expelled, BUG-160) also the public ones and any other, and the ones signed by the
    // community that she organized (they stay, but without her)
    @Query("""
        SELECT a.event.id FROM EventAttendee a
        WHERE a.user.id = :userId AND a.status <> io.github.yagogefaell.asaltamontes.event.domain.AttendeeStatus.CANCELLED
          AND a.event.community.id = :communityId
          AND (:allVisibilities = true
               OR a.event.visibility = io.github.yagogefaell.asaltamontes.event.domain.EventVisibility.COMMUNITY)
          AND a.event.status IN (io.github.yagogefaell.asaltamontes.event.domain.EventStatus.SCHEDULED, io.github.yagogefaell.asaltamontes.event.domain.EventStatus.DRAFT)
          AND (a.event.organizer.id <> :userId OR (:allVisibilities = true AND a.event.hostedByCommunity = true))
        ORDER BY a.event.id
        """)
    List<Long> findOpenCommunityEventIds(@Param("communityId") Long communityId, @Param("userId") Long userId,
                                         @Param("allVisibilities") boolean allVisibilities);

    /**
     * Events of a community she went to whose chat may still be read: not ended before {@code since} (BUG-160, the chat is
     * archived 7 days after the end). Same date rule as {@link #findOpenEventIdsOf}.
     */
    @Query("""
        SELECT a.event.id FROM EventAttendee a
        WHERE a.user.id = :userId AND a.status = io.github.yagogefaell.asaltamontes.event.domain.AttendeeStatus.GOING
          AND a.event.community.id = :communityId
          AND ((a.event.endsAt IS NOT NULL AND a.event.endsAt >= :since) OR (a.event.endsAt IS NULL AND a.event.startsAt >= :defaultEndCutoff))
        ORDER BY a.event.id
        """)
    List<Long> findCommunityEventIdsWithLiveChat(@Param("communityId") Long communityId, @Param("userId") Long userId,
                                                 @Param("since") java.time.Instant since,
                                                 @Param("defaultEndCutoff") java.time.Instant defaultEndCutoff);

    /**
     * Places affected by a block between {@code a} and {@code b} (BUG-130): events where one of them organizes and the other
     * goes or waits, whatever the state of the event (a finished one keeps a live chat for a few days). Rows are
     * (event id, attendee id).
     */
    @Query("""
        SELECT a.event.id, a.user.id FROM EventAttendee a
        WHERE a.status <> io.github.yagogefaell.asaltamontes.event.domain.AttendeeStatus.CANCELLED
          AND ((a.event.organizer.id = :a AND a.user.id = :b) OR (a.event.organizer.id = :b AND a.user.id = :a))
        ORDER BY a.event.id
        """)
    List<Object[]> findPlacesBetween(@Param("a") Long a, @Param("b") Long b);

    /** Her own place on the waitlist (null unless she is waiting): one direct query, whatever the length of the list (D-038.4). */
    @Query("""
        SELECT a.waitlistPosition FROM EventAttendee a
        WHERE a.event.id = :eventId AND a.user.id = :userId
          AND a.status = io.github.yagogefaell.asaltamontes.event.domain.AttendeeStatus.WAITLIST
        """)
    Optional<Integer> findWaitlistPosition(@Param("eventId") Long eventId, @Param("userId") Long userId);

    /** How many wait for a place: public, no names. Active accounts only, like the list; blocks do not change it (it must not depend on who looks). */
    @Query("""
        SELECT COUNT(a) FROM EventAttendee a JOIN a.user u
        WHERE a.event.id = :eventId AND a.status = io.github.yagogefaell.asaltamontes.event.domain.AttendeeStatus.WAITLIST
          AND """ + ActiveAccount.U + """
        """)
    int countWaitlist(@Param("eventId") Long eventId);

    /** How many said «Puede que sí» (T62a): public, counted like the waitlist (active accounts, the same for everybody). */
    @Query("""
        SELECT COUNT(a) FROM EventAttendee a JOIN a.user u
        WHERE a.event.id = :eventId AND a.status = io.github.yagogefaell.asaltamontes.event.domain.AttendeeStatus.MAYBE
          AND """ + ActiveAccount.U + """
        """)
    int countMaybe(@Param("eventId") Long eventId);
}
