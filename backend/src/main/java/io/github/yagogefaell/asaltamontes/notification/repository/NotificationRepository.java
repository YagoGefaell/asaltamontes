package io.github.yagogefaell.asaltamontes.notification.repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import io.github.yagogefaell.asaltamontes.notification.domain.Notification;
import io.github.yagogefaell.asaltamontes.notification.domain.NotificationType;

public interface NotificationRepository extends JpaRepository<Notification, Long> {

    String ROW = """
        SELECT new io.github.yagogefaell.asaltamontes.notification.repository.NotificationRow(
            n.publicId, n.recipientId, n.type, a.username, p.fullName, p.profilePictureUrl,
            CASE WHEN EXISTS (SELECT 1 FROM UserFollow f WHERE f.follower.id = n.recipientId AND f.following.id = n.actorId) THEN true ELSE false END,
            CASE WHEN EXISTS (SELECT 1 FROM FollowRequest fr WHERE fr.follower.id = n.recipientId AND fr.followed.id = n.actorId) THEN true ELSE false END,
            CASE WHEN p.isPublicProfile = false THEN true ELSE false END,
            n.targetType, n.targetRef, n.payload, n.actorCount, n.readAt, n.createdAt)
        FROM Notification n
        LEFT JOIN UserAccount a ON a.id = n.actorId
        LEFT JOIN a.profile p
        """;

    /** BUG-88: a native «active account» check of {@code users} aliased {@code ua} (same rule as {@code ActiveAccount.U}). */
    String ACTIVE_UA = " ua.deletion_requested_at IS NULL AND ua.deleted_at IS NULL AND ua.suspended_permanently = false"
            + " AND (ua.suspended_until IS NULL OR ua.suspended_until <= now()) ";

    /**
     * T18/T40c: hidden at read time (nothing is deleted) when there is a block between the recipient and the actor, either way (D-022); unblocking brings them
     * back. A grouped row (it has {@code recentActorIds}) stays while at least one of its latest actors is not blocked;
     * the others are decided by their actor. BUG-88: the same for an actor whose account is leaving (deletion pending)
     * or suspended right now: hidden while it lasts, back if she recovers it. A notification without actor always shows.
     */
    String VISIBLE = """
          AND CASE WHEN n.payload->'recentActorIds' IS NULL
              THEN NOT EXISTS (SELECT 1 FROM user_blocks b WHERE (b.blocker_id = n.recipient_id AND b.blocked_id = n.actor_id)
                                                           OR (b.blocker_id = n.actor_id AND b.blocked_id = n.recipient_id))
                   AND (n.actor_id IS NULL OR EXISTS (SELECT 1 FROM users ua WHERE ua.id = n.actor_id AND """ + ACTIVE_UA + """
                   ))
              ELSE EXISTS (SELECT 1 FROM jsonb_array_elements_text(n.payload->'recentActorIds') AS x(id)
                           WHERE NOT EXISTS (SELECT 1 FROM user_blocks b
                                             WHERE (b.blocker_id = n.recipient_id AND b.blocked_id = CAST(x.id AS bigint))
                                                OR (b.blocker_id = CAST(x.id AS bigint) AND b.blocked_id = n.recipient_id))
                             AND EXISTS (SELECT 1 FROM users ua WHERE ua.id = CAST(x.id AS bigint) AND """ + ACTIVE_UA + """
                             ))
              END
        """;

    /** Ids of the visible page, newest first; {@link #findRowsByPublicIds} loads them. */
    @Query(value = "SELECT n.public_id FROM notifications n WHERE n.recipient_id = :recipientId " + VISIBLE
            + " ORDER BY n.created_at DESC, n.id DESC LIMIT :lim", nativeQuery = true)
    List<UUID> findFirstPageIds(@Param("recipientId") Long recipientId, @Param("lim") int limit);

    @Query(value = "SELECT n.public_id FROM notifications n WHERE n.recipient_id = :recipientId "
            + " AND (n.created_at < :beforeAt OR (n.created_at = :beforeAt AND n.id < :beforeId)) " + VISIBLE
            + " ORDER BY n.created_at DESC, n.id DESC LIMIT :lim", nativeQuery = true)
    List<UUID> findPageBeforeIds(@Param("recipientId") Long recipientId, @Param("beforeAt") Instant beforeAt,
                                 @Param("beforeId") Long beforeId, @Param("lim") int limit);

    /** The actors of grouped notifications (internal ids in, internal ids out; they never leave the service). Only active accounts (BUG-88). */
    @Query("""
        SELECT new io.github.yagogefaell.asaltamontes.notification.repository.ActorRow(
            a.id, a.username, p.fullName, p.profilePictureUrl, CASE WHEN p.isPublicProfile = false THEN true ELSE false END)
        FROM UserAccount a LEFT JOIN a.profile p WHERE a.id IN :ids AND a.deletedAt IS NULL AND a.deletionRequestedAt IS NULL
          AND a.suspendedPermanently = false AND (a.suspendedUntil IS NULL OR a.suspendedUntil <= CURRENT_TIMESTAMP)
        """)
    List<ActorRow> findActors(@Param("ids") Collection<Long> ids);

    @Query("""
        SELECT new io.github.yagogefaell.asaltamontes.notification.repository.BlockPair(b.blocker.id, b.blocked.id)
        FROM UserBlock b WHERE (b.blocker.id IN :blockerIds AND b.blocked.id IN :blockedIds)
           OR (b.blocker.id IN :blockedIds AND b.blocked.id IN :blockerIds)
        """)
    List<BlockPair> findBlocks(@Param("blockerIds") Collection<Long> blockerIds, @Param("blockedIds") Collection<Long> blockedIds);

    /** Per group, how many of its actors have a block with the recipient, either way. */
    @Query(value = """
        SELECT n.public_id AS publicId, count(*) AS blocked
        FROM notifications n JOIN notification_actors na ON na.notification_id = n.id
        WHERE n.public_id IN (:publicIds)
          AND EXISTS (SELECT 1 FROM user_blocks b WHERE (b.blocker_id = n.recipient_id AND b.blocked_id = na.actor_id)
                                                     OR (b.blocker_id = na.actor_id AND b.blocked_id = n.recipient_id))
        GROUP BY n.public_id
        """, nativeQuery = true)
    List<BlockedCount> countBlockedActorsByGroup(@Param("publicIds") Collection<UUID> publicIds);

    interface BlockedCount {
        UUID getPublicId();

        long getBlocked();
    }

    @Query(ROW + " WHERE n.publicId IN :publicIds")
    List<NotificationRow> findRowsByPublicIds(@Param("publicIds") Collection<UUID> publicIds);

    /** Only her own notifications: the cursor of someone else's, or a missing one, is simply not found. */
    Optional<Notification> findByPublicIdAndRecipientId(UUID publicId, Long recipientId);

    /** Counts groups, not actions (T40c). */
    @Query(value = "SELECT count(*) FROM notifications n WHERE n.recipient_id = :recipientId AND n.read_at IS NULL " + VISIBLE,
            nativeQuery = true)
    long countUnread(@Param("recipientId") Long recipientId);

    long countByRecipientIdAndPublicIdIn(Long recipientId, Collection<UUID> publicIds);

    @Modifying
    @Query("UPDATE Notification n SET n.readAt = :now WHERE n.recipientId = :recipientId AND n.publicId IN :publicIds AND n.readAt IS NULL")
    int markRead(@Param("recipientId") Long recipientId, @Param("publicIds") Collection<UUID> publicIds, @Param("now") Instant now);

    @Modifying
    @Query("UPDATE Notification n SET n.readAt = :now WHERE n.recipientId = :recipientId AND n.readAt IS NULL")
    int markAllRead(@Param("recipientId") Long recipientId, @Param("now") Instant now);

    /**
     * Among {@code recipientIds}, those who already got a notification of this type from the actor since {@code since}.
     * In a group (T40c) the actor may no longer be the row's latest one, so her place in {@code recentActorIds} counts too.
     */
    default List<Long> findRecipientsNotifiedBy(Long actorId, NotificationType type, Collection<Long> recipientIds, Instant since) {
        return findRecipientsNotifiedBy(actorId, "[" + actorId + "]", type.name(), recipientIds, since);
    }

    @Query(value = """
        SELECT DISTINCT n.recipient_id FROM notifications n
        WHERE n.type = :type AND n.recipient_id IN (:recipientIds) AND n.created_at > :since
          AND (n.actor_id = :actorId OR COALESCE(n.payload->'recentActorIds', CAST('[]' AS jsonb)) @> CAST(:actorJson AS jsonb))
        """, nativeQuery = true)
    List<Long> findRecipientsNotifiedBy(@Param("actorId") Long actorId, @Param("actorJson") String actorJson,
                                        @Param("type") String type, @Param("recipientIds") Collection<Long> recipientIds,
                                        @Param("since") Instant since);

    @Modifying
    @Query("DELETE FROM Notification n WHERE n.type = :type AND n.targetRef = :targetRef AND n.readAt IS NULL AND n.recipientId IN :recipientIds")
    int deleteUnread(@Param("type") NotificationType type, @Param("targetRef") String targetRef, @Param("recipientIds") Collection<Long> recipientIds);

    /** T59d: the unread «your community published an event» of these people for one community (the newest replaces it). */
    @Modifying
    @Query(value = """
        DELETE FROM notifications
        WHERE type = 'COMMUNITY_EVENT_PUBLISHED' AND read_at IS NULL AND payload->>'communitySlug' = :communitySlug
          AND recipient_id IN (:recipientIds)
        """, nativeQuery = true)
    int deleteUnreadCommunityEvent(@Param("communitySlug") String communitySlug, @Param("recipientIds") Collection<Long> recipientIds);

    /** Deletes up to {@code batch} notifications older than the cutoff, read or not as asked; returns how many. */
    @Modifying
    @Query(value = """
        DELETE FROM notifications WHERE id IN (
            SELECT id FROM notifications
            WHERE created_at < :cutoff AND ((read_at IS NOT NULL) = :read)
            LIMIT :batch)
        """, nativeQuery = true)
    int deleteOlderThan(@Param("cutoff") Instant cutoff, @Param("read") boolean read, @Param("batch") int batch);
}
