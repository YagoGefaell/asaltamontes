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

    Optional<UserProfile> findByUserId(long userId);
    boolean existsByUserId(long userId);
    Optional<UserProfile> findByUser(io.github.yagogefaell.asaltamontes.user.domain.UserAccount user);
}