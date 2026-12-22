package io.github.yagogefaell.asaltamontes.push.repository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import io.github.yagogefaell.asaltamontes.push.domain.PushChannel;
import io.github.yagogefaell.asaltamontes.push.domain.PushDevice;

public interface PushDeviceRepository extends JpaRepository<PushDevice, Long> {

    /** At most the per-user limit of rows, so no paging is needed. */
    List<PushDevice> findByUserIdOrderByLastUsedAtDescIdDesc(Long userId);

    /** A device of this user by its public id; empty when it does not exist or is someone else's. */
    java.util.Optional<PushDevice> findByPublicIdAndUserId(UUID publicId, Long userId);

    @Modifying
    @Query("DELETE FROM PushDevice d WHERE d.publicId = :publicId AND d.userId = :userId")
    int deleteOwned(@Param("publicId") UUID publicId, @Param("userId") Long userId);

    @Modifying
    @Query("DELETE FROM PushDevice d WHERE d.channel = :channel AND d.token = :token AND d.userId = :userId")
    int deleteOwnedByToken(@Param("channel") PushChannel channel, @Param("token") String token, @Param("userId") Long userId);

    /**
     * T42b: the devices of these users, leaving out accounts that asked to be deleted (grace period or purged) and
     * suspended ones. One page of at most {@code max} rows by keyset ({@code id > afterId}, in id order): the caller
     * walks every page, so no device is always left out of a large dispatch (BUG-136).
     */
    @Query(value = """
        SELECT d.* FROM push_devices d JOIN users u ON u.id = d.user_id
        WHERE d.user_id IN (:userIds)
          AND u.deletion_requested_at IS NULL AND u.deleted_at IS NULL
          AND NOT (u.suspended_permanently OR (u.suspended_until IS NOT NULL AND u.suspended_until > now()))
          AND d.id > :afterId
        ORDER BY d.id LIMIT :max
        """, nativeQuery = true)
    List<PushDevice> findEligibleByUserIds(@Param("userIds") Collection<Long> userIds, @Param("afterId") long afterId,
                                           @Param("max") int max);

    /** T42b: same rules and paging, for the members of a conversation other than its author. */
    @Query(value = """
        SELECT d.* FROM push_devices d
        JOIN users u ON u.id = d.user_id
        JOIN conversation_participants cp ON cp.user_id = d.user_id
        JOIN conversations c ON c.id = cp.conversation_id
        WHERE c.public_id = :conversationId AND d.user_id <> :excludedUserId
          -- T55c: not to whoever muted this chat (D-049)
          AND (cp.muted_until IS NULL OR cp.muted_until <= now())
          -- T130a (D-083): no push per message of a request; she gets one notice per request
          AND cp.request_state IS NULL
          AND u.deletion_requested_at IS NULL AND u.deleted_at IS NULL
          AND NOT (u.suspended_permanently OR (u.suspended_until IS NOT NULL AND u.suspended_until > now()))
          AND d.id > :afterId
        ORDER BY d.id LIMIT :max
        """, nativeQuery = true)
    List<PushDevice> findEligibleByConversation(@Param("conversationId") UUID conversationId,
                                                @Param("excludedUserId") Long excludedUserId, @Param("afterId") long afterId,
                                                @Param("max") int max);

    /** The push service said the device is gone. By id and token: if the token changed hands meanwhile, leave it. */
    @Modifying
    @Transactional
    @Query("DELETE FROM PushDevice d WHERE d.id = :id AND d.token = :token")
    int deleteGone(@Param("id") Long id, @Param("token") String token);

    @Modifying
    @Query("DELETE FROM PushDevice d WHERE d.userId = :userId")
    int deleteAllOf(@Param("userId") Long userId);

    // Serialises the registrations of one user until the end of the transaction, so the limit cannot be exceeded
    @Query(value = "SELECT 1 FROM (SELECT pg_advisory_xact_lock(:key)) t", nativeQuery = true)
    int lockUser(@Param("key") long key);

    @Modifying
    @Query(value = """
        DELETE FROM push_devices WHERE id IN (
            SELECT id FROM push_devices WHERE user_id = :userId ORDER BY last_used_at DESC, id DESC OFFSET :max)
        """, nativeQuery = true)
    int trimToLimit(@Param("userId") Long userId, @Param("max") int max);
}
