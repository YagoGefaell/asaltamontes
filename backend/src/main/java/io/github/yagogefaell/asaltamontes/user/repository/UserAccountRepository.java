package io.github.yagogefaell.asaltamontes.user.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import io.github.yagogefaell.asaltamontes.user.dto.UserSearchDto;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

@Repository
public interface UserAccountRepository extends JpaRepository<UserAccount, Long> {
    @Query("""
        SELECT new io.github.yagogefaell.asaltamontes.user.dto.UserSearchDto(
            u.username,
            p.fullName,
            p.profilePictureUrl,
            (CASE WHEN f.id IS NOT NULL THEN true ELSE false END)
        )
        FROM UserAccount u
        LEFT JOIN u.profile p
        LEFT JOIN UserFollow f ON f.following = u AND f.follower.id = :userId
        WHERE u.id <> :userId
        AND """ + ActiveAccount.U + """
        AND NOT EXISTS (
            SELECT 1 FROM UserBlock bl
            WHERE (bl.blocker.id = :userId AND bl.blocked.id = u.id) OR (bl.blocked.id = :userId AND bl.blocker.id = u.id)
        )
        AND (:query IS NULL OR LOWER(u.username) LIKE LOWER(CONCAT('%', :query, '%')))
    """)
    Page<UserSearchDto> searchUsersByUsername(
        @Param("query") String query, 
        @Param("userId") Long userId, 
        Pageable pageable
    );

    @Query("""
        SELECT new io.github.yagogefaell.asaltamontes.user.dto.UserSearchDto(
            u.username,
            p.fullName,
            p.profilePictureUrl,
            (CASE WHEN f.id IS NOT NULL THEN true ELSE false END)
        )
        FROM UserAccount u
        LEFT JOIN u.profile p
        LEFT JOIN UserFollow f ON f.following = u AND f.follower.id = :userId
        WHERE u.id <> :userId
        AND """ + ActiveAccount.U + """
        AND NOT EXISTS (
            SELECT 1 FROM UserBlock bl
            WHERE (bl.blocker.id = :userId AND bl.blocked.id = u.id) OR (bl.blocked.id = :userId AND bl.blocker.id = u.id)
        )
    """)
    Page<UserSearchDto> searchAllUsers(@Param("userId") Long userId, Pageable pageable);
    
    /**
     * Users to follow (T31b): followed by someone {@code userId} follows, or in a community with her. Never herself,
     * anyone she already follows or has a block with in either direction. Most followed first.
     */
    @Query(value = """
        SELECT new io.github.yagogefaell.asaltamontes.user.dto.UserSearchDto(
            u.username,
            p.fullName,
            p.profilePictureUrl,
            false
        )
        FROM UserAccount u
        LEFT JOIN u.profile p
        WHERE u.id <> :userId
        AND """ + ActiveAccount.U + """
        AND NOT EXISTS (SELECT 1 FROM UserFollow own WHERE own.follower.id = :userId AND own.following.id = u.id)
        AND NOT EXISTS (
            SELECT 1 FROM UserBlock bl
            WHERE (bl.blocker.id = :userId AND bl.blocked.id = u.id) OR (bl.blocked.id = :userId AND bl.blocker.id = u.id)
        )
        AND (
            EXISTS (
                SELECT 1 FROM UserFollow mine, UserFollow theirs
                WHERE mine.follower.id = :userId AND theirs.follower.id = mine.following.id AND theirs.following.id = u.id
            )
            OR EXISTS (
                SELECT 1 FROM CommunityMember mm, CommunityMember om
                WHERE mm.userAccount.id = :userId AND om.community.id = mm.community.id AND om.userAccount.id = u.id
                AND mm.status <> io.github.yagogefaell.asaltamontes.community.domain.MemberStatus.BANNED
                AND om.status <> io.github.yagogefaell.asaltamontes.community.domain.MemberStatus.BANNED
            )
        )
        ORDER BY COALESCE(p.followersCount, 0) DESC, u.username ASC
    """, countQuery = """
        SELECT COUNT(u)
        FROM UserAccount u
        WHERE u.id <> :userId
        AND """ + ActiveAccount.U + """
        AND NOT EXISTS (SELECT 1 FROM UserFollow own WHERE own.follower.id = :userId AND own.following.id = u.id)
        AND NOT EXISTS (
            SELECT 1 FROM UserBlock bl
            WHERE (bl.blocker.id = :userId AND bl.blocked.id = u.id) OR (bl.blocked.id = :userId AND bl.blocker.id = u.id)
        )
        AND (
            EXISTS (
                SELECT 1 FROM UserFollow mine, UserFollow theirs
                WHERE mine.follower.id = :userId AND theirs.follower.id = mine.following.id AND theirs.following.id = u.id
            )
            OR EXISTS (
                SELECT 1 FROM CommunityMember mm, CommunityMember om
                WHERE mm.userAccount.id = :userId AND om.community.id = mm.community.id AND om.userAccount.id = u.id
                AND mm.status <> io.github.yagogefaell.asaltamontes.community.domain.MemberStatus.BANNED
                AND om.status <> io.github.yagogefaell.asaltamontes.community.domain.MemberStatus.BANNED
            )
        )
    """)
    Page<UserSearchDto> findSuggestions(@Param("userId") Long userId, Pageable pageable);

    @Query("""
        SELECT CASE WHEN COUNT(u) > 0 THEN true ELSE false END 
        FROM UserAccount u 
        WHERE LOWER(u.username) = LOWER(:username)
        AND u.id <> :userId
    """)
    boolean existsByUsernameExceptId(@Param("username") String username, @Param("userId") Long userId);

    @Query("""
        SELECT CASE WHEN COUNT(u) > 0 THEN TRUE ELSE FALSE END
        FROM UserAccount u
        WHERE LOWER(u.email) = LOWER(:email)
        AND u.id <> :id
    """)
    boolean existsByEmailIgnoreCaseExceptId(@Param("email") String email, @Param("id") Long id);

    boolean existsByEmailIgnoreCase(String email);
    boolean existsByUsernameIgnoreCase(String username);
    Optional<UserAccount> findByUsernameIgnoreCase(String username);

    /**
     * The account for everything that looks somebody up on behalf of someone else (profiles, follows, messages, reports...):
     * an account that asked to be deleted, or was purged, does not exist (T24c). Login and the staff keep using
     * {@link #findByUsernameIgnoreCase}.
     */
    @Query("SELECT u FROM UserAccount u WHERE LOWER(u.username) = LOWER(:username) AND u.deletionRequestedAt IS NULL AND u.deletedAt IS NULL")
    Optional<UserAccount> findVisibleByUsernameIgnoreCase(@Param("username") String username);

    long countByRoleAndDeletionRequestedAtIsNullAndDeletedAtIsNull(io.github.yagogefaell.asaltamontes.user.domain.UserAccountRole role);

    /** Only the request that flips it gets 1 (a second click, or two devices at once, change nothing). */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE UserAccount u SET u.deletionRequestedAt = :now WHERE u.id = :id AND u.deletionRequestedAt IS NULL AND u.deletedAt IS NULL")
    int requestDeletion(@Param("id") Long id, @Param("now") java.time.LocalDateTime now);

    /** Recovery: only while the grace period has not ended ({@code cutoff} = now minus the grace period) and the purge has not run. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE UserAccount u SET u.deletionRequestedAt = NULL WHERE u.id = :id AND u.deletedAt IS NULL AND u.deletionRequestedAt > :cutoff")
    int cancelDeletion(@Param("id") Long id, @Param("cutoff") java.time.LocalDateTime cutoff);

    @Query("SELECT u.deletionRequestedAt FROM UserAccount u WHERE u.id = :id")
    Optional<java.time.LocalDateTime> findDeletionRequestedAt(@Param("id") Long id);

    @Query("SELECT CASE WHEN COUNT(u) > 0 THEN true ELSE false END FROM UserAccount u WHERE u.id = :id AND u.deletedAt IS NOT NULL")
    boolean isPurged(@Param("id") Long id);

    /** Accounts whose grace period is over and still wait for the purge, oldest first. */
    @Query("SELECT u.id FROM UserAccount u WHERE u.deletedAt IS NULL AND u.deletionRequestedAt IS NOT NULL AND u.deletionRequestedAt <= :cutoff ORDER BY u.deletionRequestedAt")
    java.util.List<Long> findDueForPurge(@Param("cutoff") java.time.LocalDateTime cutoff, org.springframework.data.domain.Limit limit);
    @Query("SELECT u FROM UserAccount u WHERE LOWER(u.username) IN :usernames AND u.deletionRequestedAt IS NULL AND u.deletedAt IS NULL")
    java.util.List<UserAccount> findByLowerUsernameIn(@Param("usernames") java.util.Collection<String> usernames);
    Optional<UserAccount> findByEmailIgnoreCase(String email);

    /** Transaction-scoped lock per email: serialises the creation of one account (T25a). Released at commit or rollback. */
    @Query(value = "SELECT CAST(pg_advisory_xact_lock(hashtext(lower(:email))) AS text)", nativeQuery = true)
    String lockEmailForCreation(@Param("email") String email);
}