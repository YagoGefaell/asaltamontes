package io.github.yagogefaell.asaltamontes.message.service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.data.domain.Limit;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.yagogefaell.asaltamontes.common.exceptions.BadRequestException;
import io.github.yagogefaell.asaltamontes.common.exceptions.ForbiddenException;
import io.github.yagogefaell.asaltamontes.common.exceptions.NotFoundException;
import io.github.yagogefaell.asaltamontes.common.i18n.MessageKey;
import io.github.yagogefaell.asaltamontes.common.pagination.OpaqueCursor;
import io.github.yagogefaell.asaltamontes.message.domain.RequestState;
import io.github.yagogefaell.asaltamontes.message.dto.ChatSummaryDto;
import io.github.yagogefaell.asaltamontes.message.dto.RequestPageDto;
import io.github.yagogefaell.asaltamontes.message.repository.ConversationParticipantRepository;
import io.github.yagogefaell.asaltamontes.message.repository.ConversationRepository;
import io.github.yagogefaell.asaltamontes.message.repository.RequestRow;
import io.github.yagogefaell.asaltamontes.user.service.BlockService;
import io.github.yagogefaell.asaltamontes.user.service.UserBlocked;
import lombok.RequiredArgsConstructor;

/**
 * Message requests (T130a, D-083, matices D-018). With {@code dm_policy = EVERYONE}, a new private chat from a stranger
 * reaches her as a request: out of her chat list and counters, without push per message, and whoever sent it may send
 * one message until she accepts. Deleting it says nothing to the other side, which keeps seeing it as waiting, and
 * keeps her from writing again for {@link #DELETED_VETO}. Blocks and {@code dm_policy} stay in {@link BlockService}
 * (D-012): this only decides, among the chats it lets through, which ones are requests.
 */
@Service
@RequiredArgsConstructor
public class MessageRequestService {

    public static final Duration DELETED_VETO = Duration.ofDays(30);
    public static final int MAX_PAGE = 50;
    /** The same while pending and once deleted: she must not learn that it was deleted. */
    /** In Spanish; the error goes by its key, {@code message.request.awaitingAcceptance} (T131c). */
    public static final String AWAITING_ACCEPTANCE = "Podrás escribir más cuando acepte tu mensaje.";
    static final MessageKey NOT_FOUND = MessageKey.of("request.notFound");
    /** How long after its end a shared event still makes them acquaintances (rule 1). */
    static final int SHARED_EVENT_DAYS = 30;

    // Rule 1: she follows whoever writes, or both are in a community (not banned) or signed up to the same event
    // (waitlist included) that is not cancelled and did not end more than 30 days ago. Indexes: uk_user_follow,
    // idx_community_members_user, idx_event_attendees_user_status. Only when a chat is opened, never per message.
    private static final String KNOWS = """
            SELECT EXISTS (SELECT 1 FROM user_follow f WHERE f.follower_id = ? AND f.following_id = ?)
                OR EXISTS (SELECT 1 FROM community_members a
                           JOIN community_members b ON b.community_id = a.community_id
                           JOIN communities c ON c.id = a.community_id
                           WHERE a.user_account_id = ? AND b.user_account_id = ?
                             AND a.status <> 'BANNED' AND b.status <> 'BANNED' AND c.deleted_at IS NULL)
                OR EXISTS (SELECT 1 FROM event_attendees a
                           JOIN event_attendees b ON b.event_id = a.event_id
                           JOIN events e ON e.id = a.event_id
                           WHERE a.user_id = ? AND b.user_id = ?
                             AND a.status IN ('GOING', 'WAITLIST') AND b.status IN ('GOING', 'WAITLIST')
                             AND e.status NOT IN ('CANCELLED', 'DRAFT')
                             AND e.starts_at + COALESCE(e.duration_min * interval '1 minute', e.ends_at - e.starts_at,
                                                        interval '3 hours') > now() - make_interval(days => ?))
            """;

    private final ConversationRepository conversationRepository;
    private final ConversationParticipantRepository participantRepository;
    private final BlockService blockService;
    private final JdbcTemplate jdbc;
    private final ApplicationEventPublisher eventPublisher;

    /** What a private chat is for her: a request to her she has not accepted, or hers waiting for the other one. */
    public record View(boolean request, boolean awaitingAcceptance) {
        static final View NONE = new View(false, false);
    }

    /** Rule 1: whether {@code recipient} knows {@code initiator}, so a chat from her goes straight to the list. */
    @Transactional(readOnly = true)
    public boolean knows(Long recipientId, Long initiatorId) {
        return Boolean.TRUE.equals(jdbc.queryForObject(KNOWS, Boolean.class,
                recipientId, initiatorId, recipientId, initiatorId, recipientId, initiatorId, SHARED_EVENT_DAYS));
    }

    /** Her side and the other's of a private chat (one query; groups have no request state). */
    @Transactional(readOnly = true)
    public View view(Long conversationId, Long userId) {
        boolean request = false;
        boolean awaiting = false;
        for (Object[] row : participantRepository.findRequestStatesByConversationId(conversationId)) {
            if (userId.equals(row[0])) {
                request = true;
            } else {
                awaiting = true;
            }
        }
        return request || awaiting ? new View(request, awaiting) : View.NONE;
    }

    /**
     * {@code initiator} opens again her existing private chat with {@code recipient}. A deletion whose 30 days are
     * over lets her start again, as with a new chat: straight to the list if they know each other now, a request
     * otherwise, and nothing if a block or {@code dm_policy} would forbid a new chat (she keeps seeing it as waiting).
     */
    @Transactional
    public void reopen(Long conversationId, Long initiatorId, Long recipientId) {
        participantRepository.findRequest(conversationId, recipientId)
                .ifPresent(other -> reviveIfVetoOver(conversationId, initiatorId, recipientId, other));
    }

    /**
     * Before a message of {@code sender} in a private chat is saved. Answering a request to her accepts it (rule 5).
     * Hers waiting for the other one: only one message (rule 3), 403 otherwise, the same while pending and once
     * deleted. True when this is the first message of the request, which tells the other one (rule 8).
     */
    @Transactional
    public boolean beforeSend(Long conversationId, UUID conversationPublicId, Long senderId, Long otherId) {
        RequestState mine = participantRepository.findRequest(conversationId, senderId)
                .orElseThrow(() -> new NotFoundException(MessageKey.of("message.chat.notFound"))).state();
        if (mine != null) {
            accept(conversationId, conversationPublicId, senderId, otherId, mine);
        }
        RequestRow other = participantRepository.findRequest(conversationId, otherId).orElse(null);
        if (other == null || other.state() == null) {
            return false;
        }
        other = reviveIfVetoOver(conversationId, senderId, otherId, other);
        if (other.state() == null) {
            return false;
        }
        if (other.state() == RequestState.DELETED) {
            throw new ForbiddenException(MessageKey.of("message.request.awaitingAcceptance"));
        }
        if (participantRepository.useRequestMessage(conversationId, otherId) == 1) {
            return true;
        }
        // Already used, or she accepted (or deleted) it meanwhile: the row lock above waited for her decision
        RequestState current = participantRepository.findRequest(conversationId, otherId).map(RequestRow::state).orElse(null);
        if (current == null) {
            return false;
        }
        throw new ForbiddenException(MessageKey.of("message.request.awaitingAcceptance"));
    }

    /** Her pending requests, most recent first; for the next page, before = nextBefore (opaque, D-021). */
    @Transactional(readOnly = true)
    public RequestPageDto requests(Long userId, String beforeToken, int limit) {
        OpaqueCursor cursor = OpaqueCursor.decode(beforeToken, OpaqueCursor.CHAT);
        Long beforeId = null;
        if (cursor != null) {
            // Only a chat of hers, and always with a message: requests without one are not listed
            beforeId = conversationRepository.findIdByPublicIdAndParticipantId(cursor.publicId(), userId)
                    .orElseThrow(() -> new BadRequestException(MessageKey.of("error.cursor.invalid")));
            if (cursor.order() == null) {
                throw new BadRequestException(MessageKey.of("error.cursor.invalid"));
            }
        }
        int pageSize = Math.clamp(limit, 1, MAX_PAGE);
        Limit fetch = Limit.of(pageSize + 1);
        List<ChatSummaryDto> rows = beforeId == null
                ? conversationRepository.findRequestsForUser(userId, fetch)
                : conversationRepository.findRequestsForUserBefore(userId, cursor.order(), beforeId, fetch);
        boolean hasMore = rows.size() > pageSize;
        List<ChatSummaryDto> page = List.copyOf(rows.subList(0, Math.min(pageSize, rows.size())));
        ChatSummaryDto last = hasMore ? page.get(page.size() - 1) : null;
        return new RequestPageDto(page, hasMore,
                last == null ? null : OpaqueCursor.encode(OpaqueCursor.CHAT, last.lastMessageAt(), last.conversationId()));
    }

    @Transactional(readOnly = true)
    public long countRequests(Long userId) {
        return participantRepository.countPendingRequests(userId);
    }

    /** Rule 5: to her chat list, and whoever sent it may write again. Also a request she had deleted. 404 otherwise. */
    @Transactional
    public void accept(UUID conversationPublicId, Long userId) {
        Long conversationId = conversationIdOf(conversationPublicId, userId);
        Long otherId = participantRepository.findOtherUserIdInPrivateChat(conversationId, userId)
                .orElseThrow(() -> new NotFoundException(NOT_FOUND));
        RequestState mine = participantRepository.findRequest(conversationId, userId).map(RequestRow::state).orElse(null);
        if (mine == null || !accept(conversationId, conversationPublicId, userId, otherId, mine)) {
            throw new NotFoundException(NOT_FOUND);
        }
    }

    /**
     * Rule 6: out of her lists, without telling the other one, who cannot write to her again for 30 days. Idempotent
     * on a request already deleted (its 30 days do not start again); 404 for anything that is not a request to her.
     */
    @Transactional
    public void delete(UUID conversationPublicId, Long userId) {
        Long conversationId = conversationIdOf(conversationPublicId, userId);
        int moved = participantRepository.moveRequestState(conversationId, userId, RequestState.PENDING,
                RequestState.DELETED, now());
        if (moved == 0) {
            RequestState state = participantRepository.findRequest(conversationId, userId)
                    .map(RequestRow::state).orElse(null);
            if (state != RequestState.DELETED) {
                throw new NotFoundException(NOT_FOUND);
            }
        }
    }

    /**
     * Rule 7: blocking from a request also deletes it. Runs in the blocking transaction (BlockService publishes
     * UserBlocked synchronously); only the blocker's own request moves, the blocked side is never told (D-022.2).
     */
    @EventListener
    @Transactional
    public void onUserBlocked(UserBlocked blocked) {
        conversationRepository.findPrivateConversationBetween(blocked.blockerId(), blocked.blockedId())
                .ifPresent(chat -> participantRepository.moveRequestState(chat.getId(), blocked.blockerId(),
                        RequestState.PENDING, RequestState.DELETED, now()));
    }

    private boolean accept(Long conversationId, UUID conversationPublicId, Long userId, Long otherId, RequestState from) {
        if (participantRepository.moveRequestState(conversationId, userId, from, null, null) == 0) {
            return false;
        }
        eventPublisher.publishEvent(new MessageRequestAccepted(conversationPublicId, userId, otherId));
        return true;
    }

    /** {@code recipient}'s side after giving {@code initiator} a new start, if her deletion's 30 days are over. */
    private RequestRow reviveIfVetoOver(Long conversationId, Long initiatorId, Long recipientId, RequestRow recipient) {
        if (recipient.state() != RequestState.DELETED || recipient.at().isAfter(now().minus(DELETED_VETO))) {
            return recipient;
        }
        try {
            blockService.requireCanStartPrivateChat(initiatorId, recipientId);
        } catch (ForbiddenException e) {
            return recipient;
        }
        RequestRow next = knows(recipientId, initiatorId) ? new RequestRow(null, null) : new RequestRow(RequestState.PENDING, now());
        if (participantRepository.moveRequestState(conversationId, recipientId, RequestState.DELETED, next.state(), next.at()) == 0) {
            // She decided meanwhile: whatever she did stands
            return participantRepository.findRequest(conversationId, recipientId).orElse(recipient);
        }
        return next;
    }

    private Long conversationIdOf(UUID conversationPublicId, Long userId) {
        Long conversationId = conversationPublicId == null ? null
                : conversationRepository.findIdByPublicId(conversationPublicId).orElse(null);
        if (conversationId == null || !participantRepository.existsByConversationIdAndUserId(conversationId, userId)) {
            throw new NotFoundException(NOT_FOUND);
        }
        return conversationId;
    }

    private static LocalDateTime now() {
        return OpaqueCursor.truncate(LocalDateTime.now());
    }
}
