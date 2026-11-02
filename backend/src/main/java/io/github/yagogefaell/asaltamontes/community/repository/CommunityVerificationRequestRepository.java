package io.github.yagogefaell.asaltamontes.community.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import io.github.yagogefaell.asaltamontes.community.domain.CommunityVerificationRequest;
import jakarta.persistence.LockModeType;

public interface CommunityVerificationRequestRepository extends JpaRepository<CommunityVerificationRequest, Long> {

    @Query("""
        SELECT r FROM CommunityVerificationRequest r
        WHERE r.communityId = :communityId
        ORDER BY r.createdAt DESC, r.id DESC
    """)
    List<CommunityVerificationRequest> findLatest(@Param("communityId") Long communityId, Limit limit);

    @Query("""
        SELECT MAX(r.resolvedAt) FROM CommunityVerificationRequest r
        WHERE r.communityId = :communityId
          AND r.status = io.github.yagogefaell.asaltamontes.community.domain.VerificationStatus.REJECTED
    """)
    Optional<Instant> lastRejectionAt(@Param("communityId") Long communityId);

    @Query("""
        SELECT COUNT(r) > 0 FROM CommunityVerificationRequest r
        WHERE r.communityId = :communityId
          AND r.status = io.github.yagogefaell.asaltamontes.community.domain.VerificationStatus.PENDING
    """)
    boolean existsPending(@Param("communityId") Long communityId);

    /** Community of a request, read without locking (the caller locks the community first, then the request). */
    @Query("SELECT r.communityId FROM CommunityVerificationRequest r WHERE r.publicId = :publicId")
    Optional<Long> findCommunityIdByPublicId(@Param("publicId") UUID publicId);

    /** Row lock so two admins resolving the same request cannot both succeed. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM CommunityVerificationRequest r WHERE r.publicId = :publicId")
    Optional<CommunityVerificationRequest> lockByPublicId(@Param("publicId") UUID publicId);

    /** Closes the pending request of a community, if any, as CANCELLED. Returns how many rows changed. */
    @Modifying
    @Query("""
        UPDATE CommunityVerificationRequest r
        SET r.status = io.github.yagogefaell.asaltamontes.community.domain.VerificationStatus.CANCELLED,
            r.resolvedAt = :now
        WHERE r.communityId = :communityId
          AND r.status = io.github.yagogefaell.asaltamontes.community.domain.VerificationStatus.PENDING
    """)
    int cancelPending(@Param("communityId") Long communityId, @Param("now") Instant now);

    /** Pending queue, oldest first; the cursor is (createdAt, publicId) of the last row of the previous page (epoch and nil UUID = from the start). */
    @Query("""
        SELECT new io.github.yagogefaell.asaltamontes.community.repository.CommunityVerificationRequestRepository$QueueRow(
            r.publicId, c.slug, c.name, c.city, c.memberCount, u.username, r.reason, r.link, r.createdAt)
        FROM CommunityVerificationRequest r
        JOIN Community c ON c.id = r.communityId
        LEFT JOIN UserAccount u ON u.id = r.requestedById
        WHERE r.status = io.github.yagogefaell.asaltamontes.community.domain.VerificationStatus.PENDING
          AND (r.createdAt > :at OR (r.createdAt = :at AND r.publicId > :publicId))
        ORDER BY r.createdAt ASC, r.publicId ASC
    """)
    List<QueueRow> pendingQueue(@Param("at") Instant at, @Param("publicId") UUID publicId, Limit limit);

    record QueueRow(UUID id, String slug, String name, String city, Long memberCount, String requesterUsername,
                    String reason, String link, Instant createdAt) {
    }
}
