package io.github.yagogefaell.asaltamontes.message.dto;

import io.github.yagogefaell.asaltamontes.common.pagination.OpaqueCursor;
import io.github.yagogefaell.asaltamontes.community.domain.CommunityRole;
import io.github.yagogefaell.asaltamontes.message.domain.MessageType;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;

/**
 * A chat message. {@code cursor} is the opaque token of this message to use as {@code before} / {@code after}
 * in the history (T30c); the constructors without it are the ones the JPQL projections use.
 * <p>
 * A {@code SYSTEM} message (T12) has no sender ({@code senderUsername} is null) and carries {@code systemPayload},
 * e.g. {@code {"action": "MEMBER_ADDED", "actor": "ana", "targets": ["marta"]}}; clients compose the text from it
 * and only fall back to {@code content}. {@code systemPayload} is null in the messages of users.
 * <p>
 * {@code authorRole} (T20e) is OWNER or MODERATOR when the author is, today, the owner or a moderator of the community
 * that manages the chat; null otherwise (plain members, other chats, system messages). It is public on purpose.
 * <p>
 * {@code senderAvatarUrl} and {@code senderFullName} (T29q) are the author's current picture and display name, so the
 * chat can draw avatars without one request per author; null in SYSTEM messages (and when she has no picture).
 */
public record MessageDto(
    UUID id,
    UUID conversationId,
    String senderUsername,
    String content,
    LocalDateTime sentAt,
    MessageType type,
    Map<String, Object> systemPayload,
    String cursor,
    CommunityRole authorRole,
    String senderAvatarUrl,
    String senderFullName,
    // T55b: true only in the copy sent live to a participant with a block either way with the author (D-022.6 keeps
    // the groups working); her app shows no banner for it. Absent everywhere else
    @JsonInclude(JsonInclude.Include.NON_NULL) Boolean fromBlocked,
    // T55b: true only in the live copy for a participant who muted the chat (D-049): no banner. Absent elsewhere
    @JsonInclude(JsonInclude.Include.NON_NULL) Boolean mutedForMe,
    // BUG-148 (D-022.6): true, in a group, only for the reader who blocked the author herself (live and history), so
    // her app folds it. Never for the blocked side: she must not learn about the block (D-022.2). Absent elsewhere
    @JsonInclude(JsonInclude.Include.NON_NULL) Boolean blockedByMe
) {
    /** SYSTEM messages (no sender). */
    public MessageDto(UUID id, UUID conversationId, String senderUsername, String content, LocalDateTime sentAt,
                      MessageType type, Map<String, Object> systemPayload) {
        this(id, conversationId, senderUsername, content, sentAt, type, systemPayload, null, null);
    }

    /** What the JPQL projections use. */
    public MessageDto(UUID id, UUID conversationId, String senderUsername, String content, LocalDateTime sentAt,
                      MessageType type, Map<String, Object> systemPayload, String senderAvatarUrl, String senderFullName) {
        this(id, conversationId, senderUsername, content, sentAt, type, systemPayload,
                OpaqueCursor.encode(OpaqueCursor.MESSAGE, sentAt, id), null, senderAvatarUrl, senderFullName, null, null, null);
    }

    public MessageDto withAuthorRole(CommunityRole role) {
        return new MessageDto(id, conversationId, senderUsername, content, sentAt, type, systemPayload, cursor, role,
                senderAvatarUrl, senderFullName, fromBlocked, mutedForMe, blockedByMe);
    }

    /**
     * T55b: the live copy for one participant: a block either way with the author, and/or the chat muted by her.
     * BUG-148: {@code blockedByMe} when she is the one who blocked the author.
     */
    public MessageDto forRecipient(boolean blocked, boolean muted, boolean blockedByMe) {
        if (!blocked && !muted && !blockedByMe) {
            return this;
        }
        return new MessageDto(id, conversationId, senderUsername, content, sentAt, type, systemPayload, cursor, authorRole,
                senderAvatarUrl, senderFullName, blocked ? Boolean.TRUE : null, muted ? Boolean.TRUE : null,
                blockedByMe ? Boolean.TRUE : null);
    }

    /** BUG-148: the copy in the history of the reader who blocked the author. */
    public MessageDto withBlockedByMe() {
        return new MessageDto(id, conversationId, senderUsername, content, sentAt, type, systemPayload, cursor, authorRole,
                senderAvatarUrl, senderFullName, fromBlocked, mutedForMe, Boolean.TRUE);
    }

    /** A message of a user. */
    public MessageDto(UUID id, UUID conversationId, String senderUsername, String content, LocalDateTime sentAt,
                      String senderAvatarUrl, String senderFullName) {
        this(id, conversationId, senderUsername, content, sentAt, MessageType.USER, null, senderAvatarUrl, senderFullName);
    }
}
