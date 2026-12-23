package io.github.yagogefaell.asaltamontes.message.service;

import io.github.yagogefaell.asaltamontes.common.i18n.MessageKey;
import io.github.yagogefaell.asaltamontes.media.domain.MediaPurpose;
import io.github.yagogefaell.asaltamontes.media.service.MediaReferenceService;
import io.github.yagogefaell.asaltamontes.auth.service.VerifiedGuard;
import io.github.yagogefaell.asaltamontes.common.exceptions.BadRequestException;
import io.github.yagogefaell.asaltamontes.common.exceptions.ConflictException;
import io.github.yagogefaell.asaltamontes.common.exceptions.ForbiddenException;
import io.github.yagogefaell.asaltamontes.common.exceptions.NotFoundException;
import io.github.yagogefaell.asaltamontes.common.exceptions.UserNotFoundException;
import io.github.yagogefaell.asaltamontes.common.pagination.OpaqueCursor;
import io.github.yagogefaell.asaltamontes.message.domain.ChatType;
import io.github.yagogefaell.asaltamontes.message.domain.Conversation;
import io.github.yagogefaell.asaltamontes.message.domain.ConversationParticipant;
import io.github.yagogefaell.asaltamontes.message.domain.ManagedBy;
import io.github.yagogefaell.asaltamontes.message.domain.Message;
import io.github.yagogefaell.asaltamontes.message.domain.MessageType;
import io.github.yagogefaell.asaltamontes.message.domain.ParticipantRole;
import io.github.yagogefaell.asaltamontes.message.domain.RequestState;
import io.github.yagogefaell.asaltamontes.message.dto.ChatPageDto;
import io.github.yagogefaell.asaltamontes.message.dto.ChatResponseDto;
import io.github.yagogefaell.asaltamontes.message.dto.ChatMuteDto;
import io.github.yagogefaell.asaltamontes.message.dto.ChatSummaryDto;
import io.github.yagogefaell.asaltamontes.message.dto.MessageDeletedDto;
import io.github.yagogefaell.asaltamontes.message.dto.MessageDto;
import io.github.yagogefaell.asaltamontes.message.dto.MessagePageDto;
import io.github.yagogefaell.asaltamontes.message.repository.ConversationParticipantRepository;
import io.github.yagogefaell.asaltamontes.message.repository.ConversationRepository;
import io.github.yagogefaell.asaltamontes.message.repository.MessageRepository;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import io.github.yagogefaell.asaltamontes.infrastructure.ratelimit.UserActionLimiter;
import io.github.yagogefaell.asaltamontes.user.service.BlockService;
import io.github.yagogefaell.asaltamontes.user.service.UserService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Service
public class MessageService {

    private final MessageRepository messageRepository;
    private final ConversationRepository conversationRepository;
    private final ConversationParticipantRepository participantRepository;
    private final UserService userService;
    private final BlockService blockService;
    private final ApplicationEventPublisher eventPublisher;
    private final MediaReferenceService mediaReferences;
    private final UserActionLimiter limiter;
    private final VerifiedGuard verifiedGuard;
    private final CommunityChatService communityChat;
    private final EventChatService eventChat;
    private final ChatWritePolicy writePolicy;
    private final MessageRequestService requests;
    private final int maxGroupSize;

    public static final int MAX_CONTENT_LENGTH = 2000;
    static final MessageKey ARCHIVED = MessageKey.of("message.chat.archived");
    public static final int MAX_HISTORY_PAGE = 50;
    public static final int MAX_CHAT_PAGE = 50;
    private static final int PREVIEW_LENGTH = 30;
    private static final LocalDateTime FULL_HISTORY = LocalDateTime.of(1970, 1, 1, 0, 0);

    public MessageService(MessageRepository messageRepository, 
                          ConversationRepository conversationRepository,
                          ConversationParticipantRepository participantRepository,
                          UserService userService,
                          BlockService blockService,
                          ApplicationEventPublisher eventPublisher,
                          MediaReferenceService mediaReferences,
                          UserActionLimiter limiter,
                          VerifiedGuard verifiedGuard,
                          CommunityChatService communityChat,
                          EventChatService eventChat,
                          ChatWritePolicy writePolicy,
                          MessageRequestService requests,
                          @Value("${asaltamontes.chat.max-group-size:100}") int maxGroupSize) {
        this.messageRepository = messageRepository;
        this.conversationRepository = conversationRepository;
        this.participantRepository = participantRepository;
        this.userService = userService;
        this.blockService = blockService;
        this.eventPublisher = eventPublisher;
        this.mediaReferences = mediaReferences;
        this.limiter = limiter;
        this.verifiedGuard = verifiedGuard;
        this.communityChat = communityChat;
        this.eventChat = eventChat;
        this.writePolicy = writePolicy;
        this.requests = requests;
        this.maxGroupSize = maxGroupSize;
    }

    /**
     * Saves a message from a participant and broadcasts it after commit (ChatMessageBroadcaster).
     * Counters and the conversation preview are updated with single statements, so concurrent
     * messages never lose an update.
     */
    @Transactional
    public MessageDto processIncomingMessage(UUID conversationPublicId, Long senderId, String content) {
        String text = validateContent(content);

        // Unknown and foreign chats look the same (404), so nobody can probe which chats exist
        Long conversationId = conversationPublicId == null ? null
                : conversationRepository.findIdByPublicId(conversationPublicId).orElse(null);
        if (conversationId == null || !participantRepository.existsByConversationIdAndUserId(conversationId, senderId)) {
            throw new NotFoundException(MessageKey.of("message.chat.notFound"));
        }
        // Archived chats (every community chat, T65c / D-052.6): their participants read, nobody writes
        if (conversationRepository.isArchived(conversationId)) {
            throw new ForbiddenException(ARCHIVED);
        }
        // Event chats: read only once the event is cancelled or archived (T21)
        eventChat.requireCanWrite(conversationId, senderId);
        // "Solo la moderación puede escribir" (T37): with the mode on only the staff of the chat writes
        writePolicy.requireCanWrite(conversationId, senderId);
        // A block closes the private chat in both directions; groups keep working (T13)
        Long otherId = participantRepository.findOtherUserIdInPrivateChat(conversationId, senderId).orElse(null);
        boolean newRequest = false;
        if (otherId != null) {
            blockService.requireNotBlocked(senderId, otherId);
            // The other account asked to be deleted (or is gone): nobody would read it
            if (userService.loadUserById(otherId).isDeactivated()) {
                throw new NotFoundException(MessageKey.of("message.user.unavailable"));
            }
            // T130a (D-083): one message per request; answering one accepts it
            newRequest = requests.beforeSend(conversationId, conversationPublicId, senderId, otherId);
        }

        UserAccount sender = userService.loadUserById(senderId);

        Message message = new Message();
        message.setConversation(conversationRepository.getReferenceById(conversationId));
        message.setSender(sender);
        message.setContent(text);
        // Microsecond precision, as stored: the message cursor carries sent_at and PostgreSQL rounds nanoseconds
        message.setSentAt(OpaqueCursor.truncate(LocalDateTime.now()));
        Message savedMessage = messageRepository.save(message);

        conversationRepository.updateLastMessage(conversationId, preview(text), savedMessage.getSentAt(), sender);
        participantRepository.incrementUnreadExceptSender(conversationId, senderId);

        MessageDto dto = new MessageDto(
                savedMessage.getPublicId(),
                conversationPublicId,
                sender.getUsername(),
                savedMessage.getContent(),
                savedMessage.getSentAt(),
                sender.getProfile() == null ? null : sender.getProfile().getProfilePictureUrl(),
                sender.getProfile() == null ? null : sender.getProfile().getFullName()
        ).withAuthorRole(communityChat.authorRole(conversationId, sender.getUsername()));

        eventPublisher.publishEvent(new MessageSentEvent(dto, senderId));
        if (newRequest) {
            // One «X quiere hablarte» per request (rule 8), instead of a push per message
            eventPublisher.publishEvent(new MessageRequested(conversationPublicId, senderId, otherId));
        }
        return dto;
    }

    /**
     * Deletes a message of a chat (T20c, T29ad / D-030). The author deletes her own in any chat she is in; anyone else
     * needs moderation: the owner and the moderators of the community that manages the chat. Other chats answer 403 to
     * a non-author; a chat the caller is not in, or a message that is not in it, answer 404. The list preview is
     * recomputed and the participants are told, with the reason (author or moderation). Deleting her own message
     * leaves no trace in the moderation log.
     */
    @Transactional
    public void deleteMessage(UUID conversationPublicId, UUID messagePublicId, Long userId) {
        Long conversationId = participantConversationId(conversationPublicId, userId);
        conversationRepository.lockById(conversationId);
        Message message = messageRepository.findByPublicIdAndConversationId(messagePublicId, conversationId)
                .orElseThrow(() -> new NotFoundException(MessageKey.of("message.notFound")));
        Long authorId = message.getSender() == null ? null : message.getSender().getId();
        boolean own = authorId != null && authorId.equals(userId);
        Long communityId = null;
        if (!own) {
            // BUG-101: what she cannot read (sent before she joined a group with hidden history) is not there for her,
            // so it must not answer 403 where an unknown id answers 404
            if (message.getSentAt().isBefore(historyStart(conversationId, userId))) {
                throw new NotFoundException(MessageKey.of("message.notFound"));
            }
            communityId = communityChat.requireModerator(conversationId, userId);
        }
        if (message.getType() != MessageType.USER) {
            throw new ConflictException(MessageKey.of("message.delete.usersOnly"));
        }
        if (!own) {
            communityChat.requireCanDeleteFrom(communityId, userId, authorId);
        }
        // One statement: two deletions of the same message at once get 204 and 404, never a 500
        if (messageRepository.deleteByIdReturningCount(message.getId()) == 0) {
            throw new NotFoundException(MessageKey.of("message.notFound"));
        }
        refreshLastMessage(conversationId);
        if (!own) {
            communityChat.logMessageDeleted(communityId, userId, authorId);
        }
        eventPublisher.publishEvent(new MessageDeletedEvent(conversationPublicId, messagePublicId,
                own ? MessageDeletedDto.REASON_AUTHOR : MessageDeletedDto.REASON_MODERATION));
    }

    private void refreshLastMessage(Long conversationId) {
        Message last = messageRepository.findFirstByConversationIdOrderByIdDesc(conversationId).orElse(null);
        if (last == null) {
            conversationRepository.replaceLastMessage(conversationId, null, null, null);
        } else if (last.getType() == MessageType.USER) {
            conversationRepository.replaceLastMessage(conversationId, preview(last.getContent()), last.getSentAt(), last.getSender());
        } else {
            conversationRepository.replaceLastMessage(conversationId, last.getContent(), last.getSentAt(), null);
        }
    }

    /**
     * Removal of a user message by the moderation panel (T23c), after its permission check; any chat. Same effects as a
     * moderator deleting it: the list preview is recomputed and the participants are told. False if it was already gone.
     */
    @Transactional
    public boolean removeForModeration(Long messageId) {
        Message message = messageRepository.findById(messageId).orElse(null);
        if (message == null) {
            return false;
        }
        Long conversationId = message.getConversation().getId();
        UUID conversationPublicId = message.getConversation().getPublicId();
        UUID messagePublicId = message.getPublicId();
        conversationRepository.lockById(conversationId);
        if (messageRepository.deleteByIdReturningCount(messageId) == 0) {
            return false;
        }
        refreshLastMessage(conversationId);
        eventPublisher.publishEvent(new MessageDeletedEvent(conversationPublicId, messagePublicId, MessageDeletedDto.REASON_MODERATION));
        return true;
    }

    /** The text shown in the chat list for the last message. */
    static String preview(String text) {
        return text.length() > PREVIEW_LENGTH ? text.substring(0, PREVIEW_LENGTH).trim() + "..." : text;
    }

    private static String validateContent(String content) {
        String text = content == null ? "" : content.trim();
        if (text.isEmpty()) {
            throw new BadRequestException(MessageKey.of("message.content.empty"));
        }
        if (text.length() > MAX_CONTENT_LENGTH) {
            throw new BadRequestException(MessageKey.of("message.content.tooLong", String.valueOf(MAX_CONTENT_LENGTH)));
        }
        return text;
    }

    @Transactional(readOnly = true)
    public java.util.Optional<ChatResponseDto> getPrivateConversation(String currentUsername, String recipientUsername) {
        return conversationRepository.findPrivateConversation(currentUsername, recipientUsername)
            .map(conv -> {
                Optional<ConversationParticipant> me = participantRepository.findByConversationIdAndLowerUsername(conv.getId(),
                        currentUsername.toLowerCase(Locale.ROOT));
                return response(conv.getId(), conv.getPublicId(), me);
            });
    }

    /** A private chat for her: her mute and, T130a, whether it is a request to her or hers waiting for the other. */
    private ChatResponseDto response(Long conversationId, UUID publicId, Optional<ConversationParticipant> me) {
        MessageRequestService.View view = me.map(p -> requests.view(conversationId, p.getUser().getId()))
                .orElse(MessageRequestService.View.NONE);
        return new ChatResponseDto(publicId, muteOf(me), view.request(), view.awaitingAcceptance());
    }

    private static ChatMuteDto muteOf(Optional<ConversationParticipant> me) {
        return me.map(p -> ChatMuteDto.of(p.getMutedUntil(), Instant.now())).orElse(ChatResponseDto.NOT_MUTED);
    }

    @Transactional
    public ChatResponseDto createOrGetPrivateConversation(String currentUsername, String recipientUsername) {
        if (currentUsername.equalsIgnoreCase(recipientUsername)) {
            throw new BadRequestException(MessageKey.of("message.chat.self"));
        }

        UserAccount me = (UserAccount) userService.loadUserByUsername(currentUsername);
        UserAccount other = (UserAccount) userService.loadUserByUsername(recipientUsername);
        if (other.isDeactivated()) {
            throw new UserNotFoundException(recipientUsername);
        }

        // Whoever blocked her looks like an unknown user, as in her profile
        if (blockService.hasBlocked(other.getId(), me.getId())) {
            throw new UserNotFoundException(recipientUsername);
        }

        // Two concurrent openings of the same pair must not create two chats (BUG-187); this pair lock
        // also orders the opening after a concurrent block
        blockService.lockPair(me.getId(), other.getId());
        Optional<Conversation> existingChat = conversationRepository.findPrivateConversationBetween(me.getId(), other.getId());

        if (existingChat.isPresent()) {
            // An existing chat survives dm_policy but not a block
            blockService.requireNotBlocked(me.getId(), other.getId());
            Conversation conv = existingChat.get();
            // T130a: once the 30 days of a deleted request are over, she may start again
            requests.reopen(conv.getId(), me.getId(), other.getId());
            return response(conv.getId(), conv.getPublicId(),
                    participantRepository.findByConversationIdAndUserId(conv.getId(), me.getId()));
        }

        // Opening a new chat needs a verified email; an existing one keeps working
        verifiedGuard.require(me);
        blockService.requireCanStartPrivateChat(me.getId(), other.getId());
        // T130a (D-083): a stranger's chat reaches her as a request; an acquaintance's goes straight to her list
        boolean asRequest = !requests.knows(other.getId(), me.getId());

        Conversation newConv = createPrivateConversation(me, other, asRequest);
        return new ChatResponseDto(newConv.getPublicId(), ChatResponseDto.NOT_MUTED, false, asRequest);
    }

    @Transactional
    public ChatResponseDto createGroupConversation(String currentUsername, String groupName, String groupImage,
                                                   UUID groupMediaId, List<String> users) {
        UserAccount creator = (UserAccount) userService.loadUserByUsername(currentUsername);
        verifiedGuard.require(creator);
        limiter.groupCreate(creator.getId());
        // The creator administers the new group, so she may set its image; the image must be hers
        MediaReferenceService.Linked image = mediaReferences.link(groupMediaId, groupImage, MediaPurpose.GROUP_IMAGE,
                creator.getId(), null);

        if (users == null || users.isEmpty()) {
            throw new BadRequestException(MessageKey.of("message.group.addOne"));
        }

        Set<String> normalizedUsernames = new LinkedHashSet<>();
        for (String username : users) {
            if (username == null || username.isBlank()) {
                continue;
            }
            if (!username.equalsIgnoreCase(currentUsername)) {
                normalizedUsernames.add(username.trim());
            }
        }

        if (normalizedUsernames.isEmpty()) {
            throw new BadRequestException(MessageKey.of("message.group.addValid"));
        }

        // The creator is also a participant
        if (normalizedUsernames.size() + 1 > maxGroupSize) {
            throw new BadRequestException(MessageKey.of("message.group.max", String.valueOf(maxGroupSize)));
        }

        List<UserAccount> members = normalizedUsernames.stream()
                .map(username -> (UserAccount) userService.loadUserByUsername(username))
                .peek(member -> {
                    if (member.isDeactivated()) {
                        throw new UserNotFoundException(member.getUsername());
                    }
                })
                .toList();

        List<Long> memberIds = members.stream().map(UserAccount::getId).toList();
        // Whoever blocked the creator looks like a user that does not exist (nobody can probe who blocked her)
        Set<Long> blockers = blockService.blockersAmong(creator.getId(), memberIds);
        for (UserAccount member : members) {
            if (blockers.contains(member.getId())) {
                throw new NotFoundException(MessageKey.of("user.notFoundNamed", member.getUsername()));
            }
        }
        // T13: no block either way and each one's dm_policy, with one neutral 403
        blockService.requireCanAddToGroup(creator.getId(), memberIds);

        Conversation newConv = createGroupConversation(creator, members, groupName, image);
        // T18: the members are told they were added (the creator is not notified of her own action)
        eventPublisher.publishEvent(new AddedToGroup(newConv.getPublicId(), newConv.getGroupName(), creator.getId(),
                creator.getUsername(), memberIds));
        return new ChatResponseDto(newConv.getPublicId());
    }

    /**
     * A page of the history (T10): the {@code limit} messages before {@code before} (or the latest ones),
     * oldest first. Reading no longer marks the chat as read: that is chat.read or POST /read.
     */
    @Transactional(readOnly = true)
    public MessagePageDto getConversationHistory(UUID conversationPublicId, Long userId, String beforeToken, int limit) {
        Long conversationId = participantConversationId(conversationPublicId, userId);
        Long before = messageCursor(beforeToken, conversationId);
        LocalDateTime since = historyStart(conversationId, userId);

        int pageSize = Math.clamp(limit, 1, MAX_HISTORY_PAGE);
        // One extra row tells whether there is a previous page
        Limit fetch = Limit.of(pageSize + 1);
        List<MessageDto> newestFirst = before == null
                ? messageRepository.findLatest(conversationId, since, fetch)
                : messageRepository.findBefore(conversationId, since, before, fetch);

        boolean hasMore = newestFirst.size() > pageSize;
        List<MessageDto> page = new ArrayList<>(markBlockedAuthors(conversationId, userId, communityChat.withAuthorRoles(conversationId,
                newestFirst.subList(0, Math.min(pageSize, newestFirst.size())))));
        Collections.reverse(page);
        String nextBefore = hasMore ? page.get(0).cursor() : null;

        // T130a: a request to her keeps its links inert in her app; reading it tells the other side nothing
        MessageRequestService.View view = requests.view(conversationId, userId);
        return new MessagePageDto(page, hasMore, nextBefore, view.request(), view.awaitingAcceptance());
    }

    /**
     * The {@code limit} messages after {@code after}, oldest first (T11: what arrived while the WebSocket was down).
     * {@code hasMore} means there are newer ones: ask again with after = cursor of the last item.
     */
    @Transactional(readOnly = true)
    public MessagePageDto getMessagesAfter(UUID conversationPublicId, Long userId, String afterToken, int limit) {
        Long conversationId = participantConversationId(conversationPublicId, userId);
        Long after = messageCursor(afterToken, conversationId);
        if (after == null) {
            throw new BadRequestException(MessageKey.of("error.cursor.invalid"));
        }

        int pageSize = Math.clamp(limit, 1, MAX_HISTORY_PAGE);
        List<MessageDto> oldestFirst = messageRepository.findAfter(conversationId, historyStart(conversationId, userId),
                after, Limit.of(pageSize + 1));

        boolean hasMore = oldestFirst.size() > pageSize;
        List<MessageDto> page = List.copyOf(markBlockedAuthors(conversationId, userId, communityChat.withAuthorRoles(conversationId,
                oldestFirst.subList(0, Math.min(pageSize, oldestFirst.size())))));
        return new MessagePageDto(page, hasMore, null);
    }

    /**
     * BUG-148 (D-022.6): in a group, marks {@code blockedByMe} in the messages of the authors that the reader blocked,
     * so her app folds them. Only that direction: the blocked side must not learn about the block (D-022.2).
     * Private chats are left alone. One query for the whole page.
     */
    private List<MessageDto> markBlockedAuthors(Long conversationId, Long readerId, List<MessageDto> messages) {
        List<String> authors = messages.stream().map(MessageDto::senderUsername).filter(u -> u != null).distinct().toList();
        if (authors.isEmpty() || conversationRepository.findTypeById(conversationId).orElse(null) != ChatType.GROUP) {
            return messages;
        }
        Set<String> blocked = blockService.blockedUsernamesAmong(readerId, authors);
        if (blocked.isEmpty()) {
            return messages;
        }
        return messages.stream()
                .map(m -> m.senderUsername() != null && blocked.contains(m.senderUsername()) ? m.withBlockedByMe() : m)
                .toList();
    }

    @Transactional
    public void markConversationAsRead(UUID conversationPublicId, Long userId) {
        Long conversationId = conversationPublicId == null ? null
                : conversationRepository.findIdByPublicId(conversationPublicId).orElse(null);
        if (conversationId == null || participantRepository.resetUnread(conversationId, userId) == 0) {
            throw new NotFoundException(MessageKey.of("message.chat.notFound"));
        }
    }

    /**
     * T55c (D-049, Yago's review of #388): mutes a chat for her, with no end (on or off, no durations). Only for a
     * member: unknown and foreign chats are the same 404. Idempotent.
     */
    @Transactional
    public ChatMuteDto muteConversation(UUID conversationPublicId, Long userId) {
        setMute(conversationPublicId, userId, ChatMuteDto.FOREVER);
        return ChatMuteDto.of(ChatMuteDto.FOREVER, Instant.now());
    }

    /** T55c: back to normal. Idempotent for a member; 404 otherwise. */
    @Transactional
    public void unmuteConversation(UUID conversationPublicId, Long userId) {
        setMute(conversationPublicId, userId, null);
    }

    private void setMute(UUID conversationPublicId, Long userId, Instant until) {
        Long conversationId = conversationPublicId == null ? null
                : conversationRepository.findIdByPublicId(conversationPublicId).orElse(null);
        if (conversationId == null || participantRepository.setMutedUntil(conversationId, userId, until) == 0) {
            throw new NotFoundException(MessageKey.of("message.chat.notFound"));
        }
    }

    /** Internal id of a chat the user takes part in; unknown and foreign chats are the same 404 (no probing). */
    private Long participantConversationId(UUID conversationPublicId, Long userId) {
        Long conversationId = conversationRepository.findIdByPublicId(conversationPublicId).orElse(null);
        if (conversationId == null || !participantRepository.existsByConversationIdAndUserId(conversationId, userId)) {
            throw new NotFoundException(MessageKey.of("message.chat.notFound"));
        }
        return conversationId;
    }

    /**
     * The first moment of the history this user may read (T12). In a manual group, someone who joined later sees
     * only what was sent since she joined, unless an admin made the history visible; chats managed by a community
     * or an event, and private chats, show everything.
     */
    public LocalDateTime historyStart(Long conversationId, Long userId) {
        ConversationParticipant participant = participantRepository.findByConversationIdAndUserId(conversationId, userId)
                .orElseThrow(() -> new NotFoundException(MessageKey.of("message.chat.notFound")));
        Conversation conversation = participant.getConversation();
        boolean fromJoin = conversation.getType() == ChatType.GROUP && conversation.getManagedBy() == ManagedBy.NONE
                && !conversation.isHistoryVisibleToNew();
        return fromJoin ? participant.getJoinedAt() : FULL_HISTORY;
    }

    /**
     * Internal id of the message a cursor points to (null when there is no cursor). The token must be well formed
     * and name a message of this very chat with that exact sent_at, so it cannot point into other chats: 400.
     */
    private Long messageCursor(String token, Long conversationId) {
        OpaqueCursor cursor = OpaqueCursor.decode(token, OpaqueCursor.MESSAGE);
        if (cursor == null) {
            return null;
        }
        if (cursor.order() == null) {
            throw new BadRequestException(MessageKey.of("error.cursor.invalid"));
        }
        return messageRepository.findIdByPublicIdAndSentAt(cursor.publicId(), conversationId, cursor.order())
                .orElseThrow(() -> new BadRequestException(MessageKey.of("error.cursor.invalid")));
    }

    private Conversation createPrivateConversation(UserAccount user1, UserAccount user2, boolean asRequest) {
        Conversation conv = new Conversation();
        conv.setType(ChatType.INDIVIDUAL);
        conv.setCreatedAt(LocalDateTime.now());
        Conversation savedConv = conversationRepository.save(conv);

        ConversationParticipant p1 = new ConversationParticipant();
        p1.setConversation(savedConv);
        p1.setUser(user1);

        ConversationParticipant p2 = new ConversationParticipant();
        p2.setConversation(savedConv);
        p2.setUser(user2);
        if (asRequest) {
            p2.setRequestState(RequestState.PENDING);
            p2.setRequestAt(OpaqueCursor.truncate(LocalDateTime.now()));
        }

        participantRepository.saveAll(List.of(p1, p2));

        return savedConv;
    }

    private Conversation createGroupConversation(UserAccount creator, List<UserAccount> members, String groupName,
                                                 MediaReferenceService.Linked image) {
        Conversation conv = new Conversation();
        conv.setType(ChatType.GROUP);
        conv.setGroupName((groupName == null || groupName.isBlank()) ? "Nuevo grupo" : groupName.trim());
        conv.setGroupImage(image.url());
        conv.setGroupMediaId(image.mediaId());
        conv.setCreatedAt(LocalDateTime.now());
        conv.setCreatedBy(creator);
        Conversation savedConv = conversationRepository.save(conv);

        Set<Long> addedUsers = new LinkedHashSet<>();
        addedUsers.add(creator.getId());

        ConversationParticipant creatorParticipant = new ConversationParticipant();
        creatorParticipant.setConversation(savedConv);
        creatorParticipant.setUser(creator);
        creatorParticipant.setRole(ParticipantRole.ADMIN);

        List<ConversationParticipant> participants = new java.util.ArrayList<>();
        participants.add(creatorParticipant);

        for (UserAccount member : members) {
            if (member == null || addedUsers.contains(member.getId())) {
                continue;
            }

            ConversationParticipant participant = new ConversationParticipant();
            participant.setConversation(savedConv);
            participant.setUser(member);
            participants.add(participant);
            addedUsers.add(member.getId());
        }

        participantRepository.saveAll(participants);
        return savedConv;
    }

    /** A page of the chat list (T10b): the {@code limit} chats after the cursor, most recent first. */
    @Transactional(readOnly = true)
    public ChatPageDto getUserConversations(String username, String beforeToken, int limit) {
        OpaqueCursor cursor = OpaqueCursor.decode(beforeToken, OpaqueCursor.CHAT);
        // The cursor chat has to be one of hers. Its order value is only a keyset position in her own list
        // (it may differ from the chat's current last_message_at if a message arrived meanwhile), so it is not
        // checked against the row: the queries below only ever return her chats.
        Long beforeId = cursor == null ? null
                : conversationRepository.findIdByPublicIdAndParticipant(cursor.publicId(), username)
                        .orElseThrow(() -> new BadRequestException(MessageKey.of("error.cursor.invalid")));
        LocalDateTime beforeAt = cursor == null ? null : cursor.order();

        int pageSize = Math.clamp(limit, 1, MAX_CHAT_PAGE);
        // One extra row tells whether there is another page
        Limit fetch = Limit.of(pageSize + 1);
        List<ChatSummaryDto> rows;
        if (beforeId == null) {
            rows = conversationRepository.findChatsForUser(username, fetch);
        } else if (beforeAt != null) {
            rows = conversationRepository.findChatsForUserBefore(username, beforeAt, beforeId, fetch);
        } else {
            rows = conversationRepository.findChatsWithoutMessagesForUserBefore(username, beforeId, fetch);
        }

        boolean hasMore = rows.size() > pageSize;
        List<ChatSummaryDto> page = List.copyOf(rows.subList(0, Math.min(pageSize, rows.size())));
        ChatSummaryDto last = hasMore ? page.get(page.size() - 1) : null;

        return new ChatPageDto(
            page,
            hasMore,
            last != null ? OpaqueCursor.encode(OpaqueCursor.CHAT, last.lastMessageAt(), last.conversationId()) : null,
            participantRepository.countUnreadChats(username, Instant.now())
        );
    }
}