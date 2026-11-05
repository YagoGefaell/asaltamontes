package io.github.yagogefaell.asaltamontes.message.service;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import io.github.yagogefaell.asaltamontes.common.exceptions.ForbiddenException;
import io.github.yagogefaell.asaltamontes.community.domain.CommunityModerationLog;
import io.github.yagogefaell.asaltamontes.community.domain.ModerationAction;
import io.github.yagogefaell.asaltamontes.community.repository.CommunityMemberRepository;
import io.github.yagogefaell.asaltamontes.community.repository.CommunityModerationLogRepository;
import io.github.yagogefaell.asaltamontes.event.repository.EventRepository;
import io.github.yagogefaell.asaltamontes.message.domain.ChatType;
import io.github.yagogefaell.asaltamontes.message.domain.ChatWriteMode;
import io.github.yagogefaell.asaltamontes.message.domain.Conversation;
import io.github.yagogefaell.asaltamontes.message.domain.ManagedBy;
import io.github.yagogefaell.asaltamontes.message.domain.ParticipantRole;
import io.github.yagogefaell.asaltamontes.message.repository.ConversationParticipantRepository;
import io.github.yagogefaell.asaltamontes.message.repository.ConversationRepository;
import lombok.RequiredArgsConstructor;

/**
 * "Solo la moderación puede escribir" (T37, D-033). The staff of a chat is who switches the mode and who still writes
 * with it on: the owner and the moderators of the community that manages it (not muted nor banned: a muted moderator
 * cannot write, so she cannot silence the chat either), the organizer of its event,
 * or the admins of a manual group. Private chats have no staff and no mode.
 */
@Component
@RequiredArgsConstructor
public class ChatWritePolicy {

    static final String STAFF_ONLY = "Solo la moderación puede escribir en este chat";

    private final ConversationRepository conversationRepository;
    private final ConversationParticipantRepository participantRepository;
    private final CommunityMemberRepository memberRepository;
    private final EventRepository eventRepository;
    private final CommunityModerationLogRepository moderationLogRepository;

    public boolean isStaff(Conversation conversation, Long userId) {
        if (conversation.getType() != ChatType.GROUP) {
            return false;
        }
        Long ref = conversation.getManagedRefId();
        return switch (conversation.getManagedBy()) {
            case COMMUNITY -> memberRepository.isActiveModerator(ref, userId);
            case EVENT -> eventRepository.findById(ref)
                    .map(event -> event.getOrganizer().getId().equals(userId))
                    .orElse(false);
            case NONE -> participantRepository.findByConversationIdAndUserId(conversation.getId(), userId)
                    .map(p -> p.getRole() == ParticipantRole.ADMIN)
                    .orElse(false);
        };
    }

    /** Whether she may write with the current mode (only the mode: muting and closed chats are checked elsewhere). */
    public boolean canWrite(Conversation conversation, Long userId) {
        return conversation.getWriteMode() == ChatWriteMode.ALL || isStaff(conversation, userId);
    }

    /** Sending a message: with the mode on, anyone but the staff gets a 403 (like a muted member). */
    @Transactional(readOnly = true)
    public void requireCanWrite(Long conversationId, Long userId) {
        if (conversationRepository.findWriteMode(conversationId).orElse(ChatWriteMode.ALL) == ChatWriteMode.ALL) {
            return;
        }
        Conversation conversation = conversationRepository.findById(conversationId).orElseThrow();
        if (!isStaff(conversation, userId)) {
            throw new ForbiddenException(STAFF_ONLY);
        }
    }

    /** The chat of a community records the change in its moderation log, with STAFF or ALL as the reason. */
    void logChange(Conversation conversation, Long actorId, ChatWriteMode mode) {
        if (conversation.getManagedBy() == ManagedBy.COMMUNITY) {
            moderationLogRepository.save(new CommunityModerationLog(conversation.getManagedRefId(), actorId, null,
                    ModerationAction.CHAT_WRITE_MODE_CHANGED, mode.name()));
        }
    }
}
