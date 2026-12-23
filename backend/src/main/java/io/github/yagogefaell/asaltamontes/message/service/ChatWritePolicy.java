package io.github.yagogefaell.asaltamontes.message.service;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import io.github.yagogefaell.asaltamontes.common.exceptions.ForbiddenException;
import io.github.yagogefaell.asaltamontes.common.i18n.MessageKey;
import io.github.yagogefaell.asaltamontes.event.repository.EventRepository;
import io.github.yagogefaell.asaltamontes.message.domain.ChatType;
import io.github.yagogefaell.asaltamontes.message.domain.ChatWriteMode;
import io.github.yagogefaell.asaltamontes.message.domain.Conversation;
import io.github.yagogefaell.asaltamontes.message.domain.ParticipantRole;
import io.github.yagogefaell.asaltamontes.message.repository.ConversationParticipantRepository;
import io.github.yagogefaell.asaltamontes.message.repository.ConversationRepository;
import lombok.RequiredArgsConstructor;

/**
 * "Solo la moderación puede escribir" (T37, D-033). The staff of a chat is who switches the mode and who still writes
 * with it on: the organizer of its event, or the admins of a manual group. Private chats have no staff and no mode,
 * and neither have community chats since they are archived read only (T65c, D-052.6).
 */
@Component
@RequiredArgsConstructor
public class ChatWritePolicy {

    static final MessageKey STAFF_ONLY = MessageKey.of("message.chat.staffOnly");

    private final ConversationRepository conversationRepository;
    private final ConversationParticipantRepository participantRepository;
    private final EventRepository eventRepository;

    public boolean isStaff(Conversation conversation, Long userId) {
        if (conversation.getType() != ChatType.GROUP) {
            return false;
        }
        Long ref = conversation.getManagedRefId();
        return switch (conversation.getManagedBy()) {
            // Archived (T65c): nobody writes there, so nobody switches its mode
            case COMMUNITY -> false;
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
}
