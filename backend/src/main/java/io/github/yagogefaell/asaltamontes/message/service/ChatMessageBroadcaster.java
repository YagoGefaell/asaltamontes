package io.github.yagogefaell.asaltamontes.message.service;

import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import io.github.yagogefaell.asaltamontes.message.dto.ConversationRemovedDto;
import io.github.yagogefaell.asaltamontes.message.dto.MessageDto;
import io.github.yagogefaell.asaltamontes.message.dto.MessageDeletedDto;
import io.github.yagogefaell.asaltamontes.message.repository.ConversationParticipantRepository;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import io.github.yagogefaell.asaltamontes.user.repository.UserAccountRepository;
import io.github.yagogefaell.asaltamontes.user.service.BlockService;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Sends saved messages to every participant over WebSocket, only after the transaction that saved them
 * commits: a rolled-back message is never delivered.
 */
@Component
public class ChatMessageBroadcaster {

    private final ConversationParticipantRepository participantRepository;
    private final SimpMessagingTemplate messagingTemplate;
    private final BlockService blockService;
    private final UserAccountRepository userAccountRepository;

    public ChatMessageBroadcaster(ConversationParticipantRepository participantRepository,
                                  SimpMessagingTemplate messagingTemplate, BlockService blockService,
                                  UserAccountRepository userAccountRepository) {
        this.participantRepository = participantRepository;
        this.messagingTemplate = messagingTemplate;
        this.blockService = blockService;
        this.userAccountRepository = userAccountRepository;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onMessageSent(MessageSentEvent event) {
        // WebSocket sessions are identified by user id (WebSocketJwtInterceptor), not by username
        List<Long> participants = participantRepository.findUserIdsByConversationPublicId(event.message().conversationId());
        // T55b: everyone still gets the message (D-022.6), but whoever has a block either way with the author, or muted
        // the chat (D-049), gets it marked, so her app shows no banner (the push and the unread counter already leave
        // those out). The app cannot tell by itself: it knows neither the blocks of others nor chats it has not loaded
        Long authorId = authorId(event.message(), participants);
        Set<Long> blocked = authorId == null ? Set.of() : blockService.blockedEitherWayAmong(authorId, participants);
        // BUG-148 (D-022.6): only whoever blocked the author gets it folded; the blocked side is never told (D-022.2)
        Set<Long> blockers = blocked.isEmpty() ? Set.of() : blockService.blockersAmong(authorId, blocked);
        Set<Long> muted = participants.isEmpty() ? Set.of() : new HashSet<>(participantRepository
                .findMutedUserIdsByConversationPublicId(event.message().conversationId(), Instant.now()));
        for (Long userId : participants) {
            messagingTemplate.convertAndSendToUser(String.valueOf(userId), "/queue/messages",
                    event.message().forRecipient(blocked.contains(userId), muted.contains(userId), blockers.contains(userId)));
        }
    }

    private Long authorId(MessageDto message, List<Long> participants) {
        if (message.senderUsername() == null || participants.isEmpty()) {
            return null;
        }
        return userAccountRepository.findByUsernameIgnoreCase(message.senderUsername()).map(UserAccount::getId).orElse(null);
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onMessageDeleted(MessageDeletedEvent event) {
        MessageDeletedDto dto = new MessageDeletedDto(event.conversationId(), event.messageId(), event.reason());
        for (Long userId : participantRepository.findUserIdsByConversationPublicId(event.conversationId())) {
            messagingTemplate.convertAndSendToUser(String.valueOf(userId), "/queue/message-deletions", dto);
        }
    }

    /** The chat disappears from the list of the expelled (or the one who left, in her other sessions). */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onConversationRemoved(ConversationRemovedEvent event) {
        messagingTemplate.convertAndSendToUser(String.valueOf(event.userId()), "/queue/conversations",
                new ConversationRemovedDto(event.conversationId(), event.reason()));
    }
}
