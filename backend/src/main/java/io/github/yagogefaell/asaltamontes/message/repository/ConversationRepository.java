package io.github.yagogefaell.asaltamontes.message.repository;

import io.github.yagogefaell.asaltamontes.message.domain.Conversation;
import io.github.yagogefaell.asaltamontes.message.dto.ChatSummaryDto;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;

import org.springframework.data.domain.Limit;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface ConversationRepository extends JpaRepository<Conversation, Long> {

    // The API only knows public ids (D-021); the unique index on public_id serves these lookups
    @Query("SELECT c.id FROM Conversation c WHERE c.publicId = :publicId")
    Optional<Long> findIdByPublicId(@Param("publicId") UUID publicId);

    Optional<Conversation> findByPublicId(UUID publicId);

    // Row lock for the operations that count or change the members of a group (size cap, last admin)
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM Conversation c WHERE c.publicId = :publicId")
    Optional<Conversation> findByPublicIdForUpdate(@Param("publicId") UUID publicId);

    // Serialises the deletions of one chat (BUG-100): the next statement of the waiting one sees the other's commit
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c.id FROM Conversation c WHERE c.id = :id")
    Optional<Long> lockById(@Param("id") Long id);

    // A chat of the list cursor: it must be one of hers, so a cursor cannot probe other people's chats
    @Query("""
        SELECT c.id FROM Conversation c JOIN c.participants p
        WHERE c.publicId = :publicId AND p.user.username = :username
    """)
    Optional<Long> findIdByPublicIdAndParticipant(@Param("publicId") UUID publicId, @Param("username") String username);
    // Usernames are unique ignoring case, so the lookup ignores it too (BUG-187). Oldest first: an older bug
    // could leave two chats for one pair, and a lookup must not fail on them.
    @Query("""
        SELECT c FROM Conversation c
        JOIN c.participants p1
        JOIN c.participants p2
        WHERE c.type = io.github.yagogefaell.asaltamontes.message.domain.ChatType.INDIVIDUAL
        AND LOWER(p1.user.username) = LOWER(:user1)
        AND LOWER(p2.user.username) = LOWER(:user2)
        ORDER BY c.id
    """)
    List<Conversation> findPrivateConversations(@Param("user1") String user1, @Param("user2") String user2, Limit limit);

    default Optional<Conversation> findPrivateConversation(String user1, String user2) {
        return findPrivateConversations(user1, user2, Limit.of(1)).stream().findFirst();
    }

    /** The private chat between both users by id, oldest first if an older bug left two (BUG-187). */
    @Query("""
        SELECT c FROM Conversation c
        JOIN c.participants p1
        JOIN c.participants p2
        WHERE c.type = io.github.yagogefaell.asaltamontes.message.domain.ChatType.INDIVIDUAL
        AND p1.user.id = :userA
        AND p2.user.id = :userB
        ORDER BY c.id
    """)
    List<Conversation> findPrivateConversationsBetween(@Param("userA") Long userA, @Param("userB") Long userB, Limit limit);

    default Optional<Conversation> findPrivateConversationBetween(Long userA, Long userB) {
        return findPrivateConversationsBetween(userA, userB, Limit.of(1)).stream().findFirst();
    }

    // Chat list by cursor over (last_message_at DESC NULLS LAST, id DESC) (T10b). PostgreSQL starts from the
    // participations of the user (idx_conversation_participants_user) and sorts only her chats: no index on
    // conversations helps here, and one on last_message_at would slow down every message (EXPLAIN in #44).
    // A private chat is named by her full name, or her username when she has none; the username travels apart (T108).
    // Three queries instead of optional parameters, so PostgreSQL always gets typed ones (as in MessageRepository).
    // Archived chats (T65c) are read from where they belong, not from the list, and so are her requests (T130a).
    // awaitingAcceptance: her private chat is a request the other has not accepted (or deleted: she must not know).
    @Query("""
        SELECT new io.github.yagogefaell.asaltamontes.message.dto.ChatSummaryDto(
            c.publicId,
            CASE 
                WHEN c.type = io.github.yagogefaell.asaltamontes.message.domain.ChatType.GROUP THEN c.groupName 
                ELSE COALESCE(NULLIF(TRIM(otherProfile.fullName), ''), otherUser.username)
            END,
            otherUser.username,
            CASE 
                WHEN c.type = io.github.yagogefaell.asaltamontes.message.domain.ChatType.GROUP THEN c.groupImage 
                ELSE otherProfile.profilePictureUrl 
            END,
            c.type,
            me.unreadCount,
            c.lastMessage,
            lastSender.username,
            c.lastMessageAt,
            me.mutedUntil,
            CASE WHEN other.requestState IS NOT NULL THEN true ELSE false END
        )
        FROM Conversation c
        JOIN c.participants me ON me.user.username = :username
        LEFT JOIN c.lastSender lastSender
        LEFT JOIN c.participants other ON other.conversation.id = c.id
            AND other.user.username != :username
            AND c.type = io.github.yagogefaell.asaltamontes.message.domain.ChatType.INDIVIDUAL
        LEFT JOIN other.user otherUser
        LEFT JOIN otherUser.profile otherProfile
        WHERE me.user.username = :username AND c.archivedAt IS NULL AND me.requestState IS NULL
        ORDER BY c.lastMessageAt DESC NULLS LAST, c.id DESC
    """)
    List<ChatSummaryDto> findChatsForUser(@Param("username") String username, Limit limit);

    @Query("""
        SELECT new io.github.yagogefaell.asaltamontes.message.dto.ChatSummaryDto(
            c.publicId,
            CASE 
                WHEN c.type = io.github.yagogefaell.asaltamontes.message.domain.ChatType.GROUP THEN c.groupName 
                ELSE COALESCE(NULLIF(TRIM(otherProfile.fullName), ''), otherUser.username)
            END,
            otherUser.username,
            CASE 
                WHEN c.type = io.github.yagogefaell.asaltamontes.message.domain.ChatType.GROUP THEN c.groupImage 
                ELSE otherProfile.profilePictureUrl 
            END,
            c.type,
            me.unreadCount,
            c.lastMessage,
            lastSender.username,
            c.lastMessageAt,
            me.mutedUntil,
            CASE WHEN other.requestState IS NOT NULL THEN true ELSE false END
        )
        FROM Conversation c
        JOIN c.participants me ON me.user.username = :username
        LEFT JOIN c.lastSender lastSender
        LEFT JOIN c.participants other ON other.conversation.id = c.id
            AND other.user.username != :username
            AND c.type = io.github.yagogefaell.asaltamontes.message.domain.ChatType.INDIVIDUAL
        LEFT JOIN other.user otherUser
        LEFT JOIN otherUser.profile otherProfile
        WHERE me.user.username = :username AND c.archivedAt IS NULL AND me.requestState IS NULL
          AND (c.lastMessageAt < :beforeAt
               OR (c.lastMessageAt = :beforeAt AND c.id < :beforeId)
               OR c.lastMessageAt IS NULL)
        ORDER BY c.lastMessageAt DESC NULLS LAST, c.id DESC
    """)
    List<ChatSummaryDto> findChatsForUserBefore(@Param("username") String username, @Param("beforeAt") LocalDateTime beforeAt,
                                                @Param("beforeId") Long beforeId, Limit limit);

    @Query("""
        SELECT new io.github.yagogefaell.asaltamontes.message.dto.ChatSummaryDto(
            c.publicId,
            CASE 
                WHEN c.type = io.github.yagogefaell.asaltamontes.message.domain.ChatType.GROUP THEN c.groupName 
                ELSE COALESCE(NULLIF(TRIM(otherProfile.fullName), ''), otherUser.username)
            END,
            otherUser.username,
            CASE 
                WHEN c.type = io.github.yagogefaell.asaltamontes.message.domain.ChatType.GROUP THEN c.groupImage 
                ELSE otherProfile.profilePictureUrl 
            END,
            c.type,
            me.unreadCount,
            c.lastMessage,
            lastSender.username,
            c.lastMessageAt,
            me.mutedUntil,
            CASE WHEN other.requestState IS NOT NULL THEN true ELSE false END
        )
        FROM Conversation c
        JOIN c.participants me ON me.user.username = :username
        LEFT JOIN c.lastSender lastSender
        LEFT JOIN c.participants other ON other.conversation.id = c.id
            AND other.user.username != :username
            AND c.type = io.github.yagogefaell.asaltamontes.message.domain.ChatType.INDIVIDUAL
        LEFT JOIN other.user otherUser
        LEFT JOIN otherUser.profile otherProfile
        WHERE me.user.username = :username AND c.archivedAt IS NULL AND me.requestState IS NULL
          AND c.lastMessageAt IS NULL AND c.id < :beforeId
        ORDER BY c.lastMessageAt DESC NULLS LAST, c.id DESC
    """)
    // The cursor is already among the chats without messages (they go last)
    List<ChatSummaryDto> findChatsWithoutMessagesForUserBefore(@Param("username") String username, @Param("beforeId") Long beforeId,
                                                               Limit limit);

    // T130a (D-083): her pending requests, by cursor over (last_message_at DESC, id DESC). Only those with a message
    // (an opened chat with nothing in it is no request yet) and from accounts still there. Starts from the partial index
    // of her pending participations, so it only sorts her requests.
    @Query("""
        SELECT new io.github.yagogefaell.asaltamontes.message.dto.ChatSummaryDto(
            c.publicId,
            COALESCE(NULLIF(TRIM(otherProfile.fullName), ''), otherUser.username),
            otherUser.username,
            otherProfile.profilePictureUrl,
            c.type,
            me.unreadCount,
            c.lastMessage,
            lastSender.username,
            c.lastMessageAt,
            me.mutedUntil,
            false
        )
        FROM Conversation c
        JOIN c.participants me
        LEFT JOIN c.lastSender lastSender
        JOIN c.participants other ON other.conversation.id = c.id AND other.user.id <> :userId
        JOIN other.user otherUser
        LEFT JOIN otherUser.profile otherProfile
        WHERE me.user.id = :userId
          AND me.requestState = io.github.yagogefaell.asaltamontes.message.domain.RequestState.PENDING
          AND c.archivedAt IS NULL AND c.lastMessageAt IS NOT NULL
          AND otherUser.deletionRequestedAt IS NULL AND otherUser.deletedAt IS NULL
        ORDER BY c.lastMessageAt DESC, c.id DESC
    """)
    List<ChatSummaryDto> findRequestsForUser(@Param("userId") Long userId, Limit limit);

    @Query("""
        SELECT new io.github.yagogefaell.asaltamontes.message.dto.ChatSummaryDto(
            c.publicId,
            COALESCE(NULLIF(TRIM(otherProfile.fullName), ''), otherUser.username),
            otherUser.username,
            otherProfile.profilePictureUrl,
            c.type,
            me.unreadCount,
            c.lastMessage,
            lastSender.username,
            c.lastMessageAt,
            me.mutedUntil,
            false
        )
        FROM Conversation c
        JOIN c.participants me
        LEFT JOIN c.lastSender lastSender
        JOIN c.participants other ON other.conversation.id = c.id AND other.user.id <> :userId
        JOIN other.user otherUser
        LEFT JOIN otherUser.profile otherProfile
        WHERE me.user.id = :userId
          AND me.requestState = io.github.yagogefaell.asaltamontes.message.domain.RequestState.PENDING
          AND c.archivedAt IS NULL AND c.lastMessageAt IS NOT NULL
          AND otherUser.deletionRequestedAt IS NULL AND otherUser.deletedAt IS NULL
          AND (c.lastMessageAt < :beforeAt OR (c.lastMessageAt = :beforeAt AND c.id < :beforeId))
        ORDER BY c.lastMessageAt DESC, c.id DESC
    """)
    List<ChatSummaryDto> findRequestsForUserBefore(@Param("userId") Long userId, @Param("beforeAt") LocalDateTime beforeAt,
                                                   @Param("beforeId") Long beforeId, Limit limit);

    // A chat of the requests cursor: it must be one she takes part in, so a cursor cannot probe other people's chats
    @Query("""
        SELECT c.id FROM Conversation c JOIN c.participants p
        WHERE c.publicId = :publicId AND p.user.id = :userId
    """)
    Optional<Long> findIdByPublicIdAndParticipantId(@Param("publicId") UUID publicId, @Param("userId") Long userId);

    // One statement, and never overwritten by a message sent earlier that commits later
    @Modifying
    @Query("""
        UPDATE Conversation c
        SET c.lastMessage = :preview, c.lastMessageAt = :sentAt, c.lastSender = :sender
        WHERE c.id = :conversationId AND (c.lastMessageAt IS NULL OR c.lastMessageAt <= :sentAt)
    """)
    int updateLastMessage(@Param("conversationId") Long conversationId, @Param("preview") String preview,
                          @Param("sentAt") LocalDateTime sentAt, @Param("sender") UserAccount sender);

    // The preview of the list after the last message was deleted (null when the chat is empty)
    @Modifying
    @Query("""
        UPDATE Conversation c
        SET c.lastMessage = :preview, c.lastMessageAt = :sentAt, c.lastSender = :sender
        WHERE c.id = :conversationId
    """)
    int replaceLastMessage(@Param("conversationId") Long conversationId, @Param("preview") String preview,
                           @Param("sentAt") LocalDateTime sentAt, @Param("sender") UserAccount sender);

    // --- Chats managed by a community (T20) ---

    @Query("""
        SELECT c.id FROM Conversation c
        WHERE c.managedBy = io.github.yagogefaell.asaltamontes.message.domain.ManagedBy.COMMUNITY AND c.managedRefId = :communityId
    """)
    Optional<Long> findCommunityChatId(@Param("communityId") Long communityId);

    @Query("""
        SELECT c.publicId FROM Conversation c
        WHERE c.managedBy = io.github.yagogefaell.asaltamontes.message.domain.ManagedBy.COMMUNITY AND c.managedRefId = :communityId
    """)
    Optional<UUID> findCommunityChatPublicId(@Param("communityId") Long communityId);

    /** T65c: an archived chat is read only for everybody. One cheap lookup per message sent. */
    @Query("SELECT CASE WHEN c.archivedAt IS NOT NULL THEN true ELSE false END FROM Conversation c WHERE c.id = :conversationId")
    boolean isArchived(@Param("conversationId") Long conversationId);

    /** Private chat or group (BUG-148: only groups fold the messages of someone she blocked). */
    @Query("SELECT c.type FROM Conversation c WHERE c.id = :conversationId")
    Optional<io.github.yagogefaell.asaltamontes.message.domain.ChatType> findTypeById(@Param("conversationId") Long conversationId);

    /** Who writes in this conversation (T37). One cheap lookup per message sent. */
    @Query("SELECT c.writeMode FROM Conversation c WHERE c.id = :conversationId")
    Optional<io.github.yagogefaell.asaltamontes.message.domain.ChatWriteMode> findWriteMode(@Param("conversationId") Long conversationId);

    /** The community that manages this conversation; empty for any other chat. One cheap lookup per message sent. */
    @Query("""
        SELECT c.managedRefId FROM Conversation c
        WHERE c.id = :conversationId AND c.managedBy = io.github.yagogefaell.asaltamontes.message.domain.ManagedBy.COMMUNITY
    """)
    Optional<Long> findManagingCommunityId(@Param("conversationId") Long conversationId);

    // The chat shows the name and the image of its community
    @Modifying
    @Query("""
        UPDATE Conversation c SET c.groupName = :name, c.groupImage = :image
        WHERE c.managedBy = io.github.yagogefaell.asaltamontes.message.domain.ManagedBy.COMMUNITY AND c.managedRefId = :communityId
    """)
    int updateCommunityChatProfile(@Param("communityId") Long communityId, @Param("name") String name, @Param("image") String image);

    // --- Chats managed by an event (T21) ---

    @Query("""
        SELECT c.id FROM Conversation c
        WHERE c.managedBy = io.github.yagogefaell.asaltamontes.message.domain.ManagedBy.EVENT AND c.managedRefId = :eventId
    """)
    Optional<Long> findEventChatId(@Param("eventId") Long eventId);

    @Query("""
        SELECT c.publicId FROM Conversation c
        WHERE c.managedBy = io.github.yagogefaell.asaltamontes.message.domain.ManagedBy.EVENT AND c.managedRefId = :eventId
    """)
    Optional<UUID> findEventChatPublicId(@Param("eventId") Long eventId);

    /** The event that manages this conversation; empty for any other chat. One cheap lookup per message sent. */
    @Query("""
        SELECT c.managedRefId FROM Conversation c
        WHERE c.id = :conversationId AND c.managedBy = io.github.yagogefaell.asaltamontes.message.domain.ManagedBy.EVENT
    """)
    Optional<Long> findManagingEventId(@Param("conversationId") Long conversationId);

    // The chat shows the title and the image of its event
    @Modifying
    @Query("""
        UPDATE Conversation c SET c.groupName = :name, c.groupImage = :image
        WHERE c.managedBy = io.github.yagogefaell.asaltamontes.message.domain.ManagedBy.EVENT AND c.managedRefId = :eventId
    """)
    int updateEventChatProfile(@Param("eventId") Long eventId, @Param("name") String name, @Param("image") String image);
}
