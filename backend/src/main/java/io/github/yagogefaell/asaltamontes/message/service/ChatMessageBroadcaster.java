package io.github.yagogefaell.asaltamontes.message.service;

import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import io.github.yagogefaell.asaltamontes.message.dto.ConversationRemovedDto;
import io.github.yagogefaell.asaltamontes.message.dto.MessageDto;
import io.github.yagogefaell.asaltamontes.message.dto.MessageDeletedDto;
import io.github.yagogefaell.asaltamontes.message.dto.MessageRequestAcceptedDto;
import io.github.yagogefaell.asaltamontes.message.domain.RequestState;
import io.github.yagogefaell.asaltamontes.message.repository.ConversationParticipantRepository;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import io.github.yagogefaell.asaltamontes.user.repository.UserAccountRepository;
import io.github.yagogefaell.asaltamontes.user.service.BlockService;

import java.time.Instant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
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
        // T55b: everyone still gets the message (D-022.6), but whoever muted the chat (D-049), or blocked the author
        // herself (BUG-148), gets it marked, so her app shows no banner (and folds it, if she blocked the author). The
        // app cannot tell by itself: it knows neither chats it has not loaded nor, in the live copy, her blocks.
        // BUG-163: the blocked side gets no mark at all, the same copy as without the block (D-022.2)
        Long authorId = authorId(event.message(), participants);
        Set<Long> blockers = authorId == null ? Set.of() : blockService.blockersAmong(authorId, participants);
        Set<Long> muted = participants.isEmpty() ? Set.of() : new HashSet<>(participantRepository
                .findMutedUserIdsByConversationPublicId(event.message().conversationId(), Instant.now()));
        // T130a (D-083): a request to her goes to her requests, not to her chat list; one she deleted, nowhere
        Map<Long, RequestState> requests = new HashMap<>();
        if (!participants.isEmpty()) {
            for (Object[] row : participantRepository.findRequestStatesByConversationPublicId(event.message().conversationId())) {
                requests.put((Long) row[0], (RequestState) row[1]);
            }
        }
        for (Long userId : participants) {
            RequestState request = requests.get(userId);
            if (request == RequestState.DELETED) {
                continue;
            }
            messagingTemplate.convertAndSendToUser(String.valueOf(userId),
                    request == RequestState.PENDING ? "/queue/message-requests" : "/queue/messages",
                    event.message().forRecipient(muted.contains(userId), blockers.contains(userId)));
        }
    }

    /** T130a: whoever sent the request may write again; the other sessions of whoever accepted it move the chat. */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onRequestAccepted(MessageRequestAccepted event) {
        MessageRequestAcceptedDto dto = new MessageRequestAcceptedDto(event.conversationId());
        for (Long userId : List.of(event.senderId(), event.recipientId())) {
            messagingTemplate.convertAndSendToUser(String.valueOf(userId), "/queue/request-accepted", dto);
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
