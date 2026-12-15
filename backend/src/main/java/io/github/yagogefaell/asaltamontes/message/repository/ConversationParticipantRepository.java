package io.github.yagogefaell.asaltamontes.message.repository;

import io.github.yagogefaell.asaltamontes.message.domain.ConversationParticipant;
import io.github.yagogefaell.asaltamontes.message.dto.ParticipantDto;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface ConversationParticipantRepository extends JpaRepository<ConversationParticipant, Long> {
    List<ConversationParticipant> findByConversationId(Long conversationId);
    Optional<ConversationParticipant> findByUserUsername(String username);
    Optional<ConversationParticipant> findByConversationIdAndUserUsername(Long conversationId, String username);
    boolean existsByConversationIdAndUserId(Long conversationId, Long userId);

    @Query("SELECT p.user.id FROM ConversationParticipant p WHERE p.conversation.publicId = :conversationPublicId")
    List<Long> findUserIdsByConversationPublicId(@Param("conversationPublicId") UUID conversationPublicId);

    // T55b: who has this chat muted right now (D-049): their live copy says so and shows no banner
    @Query("""
        SELECT p.user.id FROM ConversationParticipant p
        WHERE p.conversation.publicId = :conversationPublicId AND p.mutedUntil > :now
    """)
    List<Long> findMutedUserIdsByConversationPublicId(@Param("conversationPublicId") UUID conversationPublicId,
                                                      @Param("now") java.time.Instant now);

    // Single atomic statement: concurrent messages never lose an increment.
    // Whoever has a block with the sender, in either direction, is not counted (D-022, BUG-078): the counter
    // must match what she sees, and must not reveal activity of a blocked user.
    // Rows are locked in id order, so two messages in the same big chat queue up instead of deadlocking (BUG-073).
    @Modifying
    @Query(nativeQuery = true, value = """
        UPDATE conversation_participants SET unread_count = unread_count + 1
        WHERE id IN (
            SELECT p.id FROM conversation_participants p
            WHERE p.conversation_id = :conversationId AND p.user_id <> :senderId
              AND NOT EXISTS (SELECT 1 FROM user_blocks b
                              WHERE (b.blocker_id = p.user_id AND b.blocked_id = :senderId)
                                 OR (b.blocker_id = :senderId AND b.blocked_id = p.user_id))
            ORDER BY p.id
            FOR UPDATE
        )
    """)
    int incrementUnreadExceptSender(@Param("conversationId") Long conversationId, @Param("senderId") Long senderId);

    Optional<ConversationParticipant> findByConversationIdAndUserId(Long conversationId, Long userId);

    long countByConversationId(Long conversationId);

    /** Public ids of the manual groups she is in, to apply the rules of leaving a group when her account is deleted (T24c). */
    @Query("""
        SELECT p.conversation.publicId FROM ConversationParticipant p
        WHERE p.user.id = :userId
          AND p.conversation.type = io.github.yagogefaell.asaltamontes.message.domain.ChatType.GROUP
          AND p.conversation.managedBy = io.github.yagogefaell.asaltamontes.message.domain.ManagedBy.NONE
    """)
    List<java.util.UUID> findManualGroupPublicIdsOf(@Param("userId") Long userId);

    // The other member of a private chat (empty for groups), to apply blocks when sending (T13)
    @Query("""
        SELECT p.user.id FROM ConversationParticipant p
        WHERE p.conversation.id = :conversationId AND p.user.id <> :userId
          AND p.conversation.type = io.github.yagogefaell.asaltamontes.message.domain.ChatType.INDIVIDUAL
    """)
    Optional<Long> findOtherUserIdInPrivateChat(@Param("conversationId") Long conversationId, @Param("userId") Long userId);

    // The group's members, admins first, then by seniority (T12). One page of at most 50 (the controller clamps it).
    @Query(value = """
        SELECT new io.github.yagogefaell.asaltamontes.message.dto.ParticipantDto(
            u.username, pr.fullName, pr.profilePictureUrl, p.role, p.joinedAt)
        FROM ConversationParticipant p JOIN p.user u LEFT JOIN u.profile pr
        WHERE p.conversation.id = :conversationId AND u.deletionRequestedAt IS NULL
        ORDER BY CASE WHEN p.role = io.github.yagogefaell.asaltamontes.message.domain.ParticipantRole.ADMIN THEN 0 ELSE 1 END,
                 p.joinedAt, p.id
    """, countQuery = "SELECT COUNT(p) FROM ConversationParticipant p WHERE p.conversation.id = :conversationId")
    Page<ParticipantDto> findParticipantPage(@Param("conversationId") Long conversationId, Pageable pageable);

    // The member who has been in the group the longest, to be promoted when the last admin leaves (excluding her)
    @Query("""
        SELECT p FROM ConversationParticipant p
        WHERE p.conversation.id = :conversationId AND p.user.id <> :excludedUserId
        ORDER BY p.joinedAt, p.id
    """)
    List<ConversationParticipant> findOldestExcluding(@Param("conversationId") Long conversationId,
                                                      @Param("excludedUserId") Long excludedUserId, Limit limit);

    @Query("SELECT COUNT(p) FROM ConversationParticipant p WHERE p.conversation.id = :conversationId AND p.role = io.github.yagogefaell.asaltamontes.message.domain.ParticipantRole.ADMIN")
    long countAdmins(@Param("conversationId") Long conversationId);

    @Query("SELECT p.user.id FROM ConversationParticipant p WHERE p.conversation.id = :conversationId AND p.user.id IN :userIds")
    List<Long> findParticipantUserIds(@Param("conversationId") Long conversationId, @Param("userIds") java.util.Collection<Long> userIds);

    @Query("SELECT p FROM ConversationParticipant p WHERE p.conversation.id = :conversationId AND LOWER(p.user.username) = :username")
    Optional<ConversationParticipant> findByConversationIdAndLowerUsername(@Param("conversationId") Long conversationId, @Param("username") String username);

    @Modifying
    @Query("""
        UPDATE ConversationParticipant p
        SET p.unreadCount = 0
        WHERE p.conversation.id = :conversationId AND p.user.id = :userId
    """)
    int resetUnread(@Param("conversationId") Long conversationId, @Param("userId") Long userId);

    // Badge of the navigation bar, split by half of the list (T67): chats with something unread, including those not
    // loaded yet (T10b). Only chats the list shows: not muted ones (T55c, D-049; `now` comes from Java, the same clock
    // that set the mute), not archived ones (T65c), not the chats of events over for more than 7 days. Empty chats
    // never have anything unread. Row: [events, privates]
    @Query("""
        SELECT COALESCE(SUM(CASE WHEN c.managedBy = io.github.yagogefaell.asaltamontes.message.domain.ManagedBy.EVENT THEN 1 ELSE 0 END), 0),
               COALESCE(SUM(CASE WHEN c.managedBy = io.github.yagogefaell.asaltamontes.message.domain.ManagedBy.NONE THEN 1 ELSE 0 END), 0)
        FROM ConversationParticipant p JOIN p.conversation c
        WHERE p.user.username = :username AND p.unreadCount > 0
          AND (p.mutedUntil IS NULL OR p.mutedUntil <= :now)
          AND c.archivedAt IS NULL
          AND (c.managedBy = io.github.yagogefaell.asaltamontes.message.domain.ManagedBy.NONE
               OR (c.managedBy = io.github.yagogefaell.asaltamontes.message.domain.ManagedBy.EVENT
                   AND EXISTS (SELECT 1 FROM Event e WHERE e.id = c.managedRefId
                               AND ((e.endsAt IS NOT NULL AND e.endsAt >= :endedSince)
                                    OR (e.endsAt IS NULL AND e.startsAt >= :startedSince)))))
    """)
    List<Object[]> countUnreadChatsByInbox(@Param("username") String username, @Param("now") java.time.Instant now,
                                           @Param("endedSince") java.time.Instant endedSince,
                                           @Param("startedSince") java.time.Instant startedSince);

    // Same total by id, for the badge of the app icon (T49b): the same chats left out
    @Query("""
        SELECT COUNT(p) FROM ConversationParticipant p JOIN p.conversation c
        WHERE p.user.id = :userId AND p.unreadCount > 0
          AND (p.mutedUntil IS NULL OR p.mutedUntil <= :now)
          AND c.archivedAt IS NULL
          AND (c.managedBy = io.github.yagogefaell.asaltamontes.message.domain.ManagedBy.NONE
               OR (c.managedBy = io.github.yagogefaell.asaltamontes.message.domain.ManagedBy.EVENT
                   AND EXISTS (SELECT 1 FROM Event e WHERE e.id = c.managedRefId
                               AND ((e.endsAt IS NOT NULL AND e.endsAt >= :endedSince)
                                    OR (e.endsAt IS NULL AND e.startsAt >= :startedSince)))))
    """)
    long countUnreadChatsByUserId(@Param("userId") Long userId, @Param("now") java.time.Instant now,
                                  @Param("endedSince") java.time.Instant endedSince,
                                  @Param("startedSince") java.time.Instant startedSince);

    // T55c: one statement; 0 rows = she is not in that chat
    @Modifying
    @Query("""
        UPDATE ConversationParticipant p SET p.mutedUntil = :until
        WHERE p.conversation.id = :conversationId AND p.user.id = :userId
    """)
    int setMutedUntil(@Param("conversationId") Long conversationId, @Param("userId") Long userId,
                      @Param("until") java.time.Instant until);

    // --- Chats managed by a community (T20) ---

    @Query("SELECT p.user.id FROM ConversationParticipant p WHERE p.conversation.id = :conversationId")
    List<Long> findUserIdsByConversationId(@Param("conversationId") Long conversationId);

    // T65c: she is still in the archived chat of the community and it has messages to read
    @Query("""
        SELECT CASE WHEN COUNT(p) > 0 THEN true ELSE false END FROM ConversationParticipant p
        WHERE p.user.id = :userId
          AND p.conversation.managedBy = io.github.yagogefaell.asaltamontes.message.domain.ManagedBy.COMMUNITY
          AND p.conversation.managedRefId = :communityId AND p.conversation.lastMessageAt IS NOT NULL
    """)
    boolean hasArchivedCommunityChat(@Param("communityId") Long communityId, @Param("userId") Long userId);

    // --- Chats managed by an event (T21): the participants are the GOING attendees ---

    // Idempotent, and decided in the same statement: only if she is going right now (a leave committed a moment ago
    // cannot be undone by a concurrent access)
    @Modifying
    @Query(value = """
        INSERT INTO conversation_participants (conversation_id, user_id, role, unread_count, joined_at)
        SELECT :conversationId, a.user_id, 'MEMBER', 0, :joinedAt
        FROM event_attendees a
        WHERE a.event_id = :eventId AND a.user_id = :userId AND a.status = 'GOING'
        ON CONFLICT (conversation_id, user_id) DO NOTHING
    """, nativeQuery = true)
    int addEventAttendeeIfAbsent(@Param("conversationId") Long conversationId, @Param("eventId") Long eventId,
                                 @Param("userId") Long userId, @Param("joinedAt") java.time.LocalDateTime joinedAt);

    @Modifying
    @Query(value = """
        INSERT INTO conversation_participants (conversation_id, user_id, role, unread_count, joined_at)
        SELECT :conversationId, a.user_id, 'MEMBER', 0, :joinedAt
        FROM event_attendees a
        WHERE a.event_id = :eventId AND a.status = 'GOING'
        ON CONFLICT (conversation_id, user_id) DO NOTHING
    """, nativeQuery = true)
    int addEventAttendees(@Param("conversationId") Long conversationId, @Param("eventId") Long eventId,
                          @Param("joinedAt") java.time.LocalDateTime joinedAt);

    @Modifying
    @Query("DELETE FROM ConversationParticipant p WHERE p.conversation.id = :conversationId AND p.user.id = :userId")
    int deleteByConversationIdAndUserId(@Param("conversationId") Long conversationId, @Param("userId") Long userId);

    @Modifying
    @Query("DELETE FROM ConversationParticipant p WHERE p.conversation.id = :conversationId")
    int deleteByConversationId(@Param("conversationId") Long conversationId);
}
