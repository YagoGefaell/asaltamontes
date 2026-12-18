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
            (CASE WHEN f.id IS NOT NULL THEN true ELSE false END),
            (CASE WHEN EXISTS (SELECT 1 FROM FollowRequest fr WHERE fr.follower.id = :userId AND fr.followed.id = u.id)
                  THEN true ELSE false END),
            (CASE WHEN p.isPublicProfile = false THEN true ELSE false END),
            (CASE WHEN u.verifiedAt IS NOT NULL THEN true ELSE false END)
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
        AND (:query IS NULL OR LOWER(u.username) LIKE LOWER(CONCAT('%', :query, '%')) ESCAPE '\\')
    """)
    // query: LIKE wildcards already escaped by the caller (UserService.escapeLike)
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
            (CASE WHEN f.id IS NOT NULL THEN true ELSE false END),
            (CASE WHEN EXISTS (SELECT 1 FROM FollowRequest fr WHERE fr.follower.id = :userId AND fr.followed.id = u.id)
                  THEN true ELSE false END),
            (CASE WHEN p.isPublicProfile = false THEN true ELSE false END),
            (CASE WHEN u.verifiedAt IS NOT NULL THEN true ELSE false END)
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
     * {@link #findByUsernameIgnoreCase}. The hidden STAFF account (T45a) does not exist for anyone: 404 like an unknown user.
     */
    @Query("SELECT u FROM UserAccount u WHERE LOWER(u.username) = LOWER(:username) AND u.deletionRequestedAt IS NULL AND u.deletedAt IS NULL AND u.accountType <> io.github.yagogefaell.asaltamontes.user.domain.UserAccountType.STAFF")
    Optional<UserAccount> findVisibleByUsernameIgnoreCase(@Param("username") String username);

    /**
     * Locks every active administrator (always in id order, so two callers cannot deadlock) and returns their ids. Whoever
     * asks second waits for the first to commit and then sees the rows as they are after it (BUG-89).
     */
    @Query(value = "SELECT id FROM users WHERE role = 'ADMIN' AND account_type <> 'STAFF' AND deletion_requested_at IS NULL AND deleted_at IS NULL ORDER BY id FOR UPDATE", nativeQuery = true)
    java.util.List<Long> lockActiveAdminIds();

    /**
     * T78 (D-062): publishing her events one after the other, so two at the same time cannot both slip under the limit of
     * open events. NO KEY UPDATE: rows that only point at her (a new event, a message) are not held up by it.
     */
    @Query(value = "SELECT id FROM users WHERE id = :id FOR NO KEY UPDATE", nativeQuery = true)
    Optional<Long> lockToPublishEvents(@Param("id") Long id);

    /** Active STAFF accounts other than {@code keepId}: the ones left behind when {@code STAFF_ADMIN_USERNAME} changes (T45a). */
    @Query("SELECT u FROM UserAccount u WHERE u.accountType = io.github.yagogefaell.asaltamontes.user.domain.UserAccountType.STAFF AND u.id <> :keepId AND u.suspendedPermanently = false")
    java.util.List<UserAccount> findActiveStaffExcept(@Param("keepId") Long keepId);

    /** T121: an active STAFF account with another username, so the demo seed never adds a second administrator. */
    @Query("SELECT CASE WHEN COUNT(u) > 0 THEN true ELSE false END FROM UserAccount u WHERE u.accountType = io.github.yagogefaell.asaltamontes.user.domain.UserAccountType.STAFF "
            + "AND LOWER(u.username) <> LOWER(:username) AND u.suspendedPermanently = false")
    boolean existsActiveStaffOtherThan(@Param("username") String username);

    /** T121: person accounts whose email is not in {@code domain} (the seed's), i.e. not created by the demo seed. */
    @Query("SELECT COUNT(u) FROM UserAccount u WHERE u.accountType <> io.github.yagogefaell.asaltamontes.user.domain.UserAccountType.STAFF "
            + "AND (u.email IS NULL OR LOWER(u.email) NOT LIKE CONCAT('%@', LOWER(:domain)))")
    long countPersonAccountsOutsideEmailDomain(@Param("domain") String domain);

    /** T24g: sets the first password of a Google-only account. 0 if it already has one (two requests at once: one wins). */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE UserAccount u SET u.passwordHash = :hash WHERE u.id = :id AND u.passwordHash IS NULL AND u.deletedAt IS NULL")
    int setFirstPassword(@Param("id") Long id, @Param("hash") String hash);

    /**
     * BUG-083: an unverified account with a password becomes verified and passwordless. A bulk, conditional update so it
     * does not depend on an entity that an earlier bulk update may have detached (recovering a pending deletion), and so
     * two logins at once claim it once. The hidden STAFF account is never touched.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE UserAccount u SET u.isVerified = true, u.passwordHash = NULL WHERE u.id = :id AND u.isVerified = false "
            + "AND u.passwordHash IS NOT NULL AND u.accountType <> io.github.yagogefaell.asaltamontes.user.domain.UserAccountType.STAFF")
    int claimUnverified(@Param("id") Long id);

    /**
     * T77: gives the ✓ to an account that does not have it. Native because the entity maps the column read-only. 0 if it
     * was already verified (two admins at once: one wins), or was purged, asked to be deleted or is STAFF meanwhile.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = "UPDATE users SET verified_at = now() WHERE id = :id AND verified_at IS NULL "
            + "AND deleted_at IS NULL AND deletion_requested_at IS NULL AND account_type <> 'STAFF'", nativeQuery = true)
    int markVerified(@Param("id") Long id);

    /** T77: takes the ✓ away. 0 if it did not have it. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = "UPDATE users SET verified_at = NULL WHERE id = :id AND verified_at IS NOT NULL", nativeQuery = true)
    int clearVerified(@Param("id") Long id);

    /** BUG-145: suspends only an account that is not suspended now (permanently, or until a date still ahead). */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE UserAccount u SET u.suspendedPermanently = :permanent, u.suspendedUntil = :until WHERE u.id = :id "
            + "AND u.suspendedPermanently = false AND (u.suspendedUntil IS NULL OR u.suspendedUntil <= :now)")
    int suspendIfNotSuspended(@Param("id") Long id, @Param("permanent") boolean permanent,
                              @Param("until") java.time.LocalDateTime until, @Param("now") java.time.LocalDateTime now);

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
    @Query("SELECT u FROM UserAccount u WHERE LOWER(u.username) IN :usernames AND u.deletionRequestedAt IS NULL AND u.deletedAt IS NULL AND u.accountType <> io.github.yagogefaell.asaltamontes.user.domain.UserAccountType.STAFF")
    java.util.List<UserAccount> findByLowerUsernameIn(@Param("usernames") java.util.Collection<String> usernames);
    Optional<UserAccount> findByEmailIgnoreCase(String email);

    /** Transaction-scoped lock per email: serialises the creation of one account (T25a). Released at commit or rollback. */
    @Query(value = "SELECT CAST(pg_advisory_xact_lock(hashtext(lower(:email))) AS text)", nativeQuery = true)
    String lockEmailForCreation(@Param("email") String email);
}