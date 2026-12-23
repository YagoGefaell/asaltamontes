package io.github.yagogefaell.asaltamontes.user.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import io.github.yagogefaell.asaltamontes.user.domain.UserProfile;

@Repository
public interface UserProfileRepository extends JpaRepository<UserProfile, Long> {
    /**
     * T90 (D-072): how many events she went to (confirmed, D-063, and still going, like «N fueron»), the public number of
     * her profile. Native so that user does not depend on event; idx_event_attendees_user_status serves it.
     */
    @Query(value = """
        SELECT count(*) FROM event_attendees a JOIN events e ON e.id = a.event_id
        WHERE a.user_id = :userId AND a.status = 'GOING' AND a.attended = true AND e.status = 'SCHEDULED'
        """, nativeQuery = true)
    long countAttendedEvents(@Param("userId") Long userId);

    @Modifying
    @Query("""
        update UserProfile p
        set p.followersCount = p.followersCount + 1
        where p.user.id = :userId
    """)
    void incrementFollowers(@Param("userId") Long userId);

    @Modifying
    @Query("""
        update UserProfile p
        set p.followersCount = p.followersCount - 1
        where p.user.id = :userId and p.followersCount > 0
    """)
    void decrementFollowers(@Param("userId") Long userId);

    @Modifying
    @Query("""
        update UserProfile p
        set p.followingCount = p.followingCount + 1
        where p.user.id = :userId
    """)
    void incrementFollowing(@Param("userId") Long userId);

    @Modifying
    @Query("""
        update UserProfile p
        set p.followingCount = p.followingCount - 1
        where p.user.id = :userId and p.followingCount > 0
    """)
    void decrementFollowing(@Param("userId") Long userId);

    @Modifying
    @Query("""
        update UserProfile p
        set p.followingCount = (
            select count(f)
            from UserFollow f
            where f.follower.id = p.user.id
        )
        where p.user.id in :ids
    """)
    void recountFollowingByIds(List<Long> ids);

    @Modifying
    @Query("""
        update UserProfile p
        set p.followersCount = (
            select count(f)
            from UserFollow f
            where f.following.id = p.user.id
        )
        where p.user.id in :ids
    """)
    void recountFollowersByIds(List<Long> ids);
    
    /** Keyset page of profile owners, ordered by id: stable even while the batches update the rows being walked. */
    @Query("""
        select p.user.id
        from UserProfile p
        where p.user.id > :afterId
        order by p.user.id
    """)
    List<Long> findUserIdsAfter(@Param("afterId") Long afterId, Pageable pageable);

    @Query("select p.isPublicProfile from UserProfile p where p.user.id = :userId")
    Optional<Boolean> findIsPublicProfile(@Param("userId") Long userId);

    /** Her saved language (T131c): null when she has not chosen one. */
    @Query("select p.locale from UserProfile p where p.user.id = :userId")
    Optional<String> findLocale(@Param("userId") Long userId);

    /** Several follows approved at once (a profile turned public): one statement per counter, not one per follower. */
    @Modifying
    @Query("update UserProfile p set p.followersCount = p.followersCount + :n where p.user.id = :userId")
    void addFollowers(@Param("userId") Long userId, @Param("n") long n);

    @Modifying
    @Query("update UserProfile p set p.followingCount = p.followingCount + 1 where p.user.id in :ids")
    void incrementFollowingByIds(@Param("ids") java.util.Collection<Long> ids);

    @Query("select p.dmPolicy from UserProfile p where p.user.id = :userId")
    Optional<io.github.yagogefaell.asaltamontes.user.domain.DmPolicy> findDmPolicy(@Param("userId") Long userId);

    /** {@code [userId, dmPolicy]} of each of {@code userIds} (one query). */
    @Query("select p.user.id, p.dmPolicy from UserProfile p where p.user.id in :userIds")
    List<Object[]> findDmPolicies(@Param("userIds") java.util.Collection<Long> userIds);

    /**
     * T86a: the steps of «Primeros pasos». A community counts while she is in it (muted too, banned not; a community
     * merged into another no longer exists), an event while she is going or waiting for a place (organised ones too).
     * T101: a photo (uploaded, or copied from Google) and a bio count unless they are blank.
     */
    @Query(value = """
        SELECT p.first_steps_dismissed_at IS NOT NULL AS dismissed,
               (p.avatar_media_id IS NOT NULL OR NULLIF(btrim(p.profile_picture_url), '') IS NOT NULL) AS photo,
               NULLIF(btrim(p.bio), '') IS NOT NULL AS bio,
               p.home_lat IS NOT NULL AS zone,
               EXISTS (SELECT 1 FROM community_members m JOIN communities c ON c.id = m.community_id
                       WHERE m.user_account_id = p.user_id AND m.status <> 'BANNED' AND c.merged_into_id IS NULL) AS community,
               EXISTS (SELECT 1 FROM event_attendees a
                       WHERE a.user_id = p.user_id AND a.status IN ('GOING', 'WAITLIST')) AS event,
               u.created_at > :since AS recent
        FROM user_profiles p JOIN users u ON u.id = p.user_id
        WHERE p.user_id = :userId
        """, nativeQuery = true)
    Optional<FirstStepsRow> findFirstSteps(@Param("userId") long userId, @Param("since") java.time.LocalDateTime since);

    @Modifying
    @Query("update UserProfile p set p.firstStepsDismissedAt = CURRENT_TIMESTAMP where p.user.id = :userId and p.firstStepsDismissedAt is null")
    void dismissFirstSteps(@Param("userId") long userId);

    Optional<UserProfile> findByUserId(long userId);
    boolean existsByUserId(long userId);
    Optional<UserProfile> findByUser(io.github.yagogefaell.asaltamontes.user.domain.UserAccount user);
}