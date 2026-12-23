package io.github.yagogefaell.asaltamontes.message.service;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.yagogefaell.asaltamontes.common.exceptions.ForbiddenException;
import io.github.yagogefaell.asaltamontes.common.exceptions.NotFoundException;
import io.github.yagogefaell.asaltamontes.common.i18n.MessageKey;
import io.github.yagogefaell.asaltamontes.community.domain.Community;
import io.github.yagogefaell.asaltamontes.community.domain.CommunityModerationLog;
import io.github.yagogefaell.asaltamontes.community.domain.CommunityRole;
import io.github.yagogefaell.asaltamontes.message.dto.MessageDto;
import io.github.yagogefaell.asaltamontes.community.domain.MemberStatus;
import io.github.yagogefaell.asaltamontes.community.domain.ModerationAction;
import io.github.yagogefaell.asaltamontes.community.repository.CommunityModerationLogRepository;
import io.github.yagogefaell.asaltamontes.community.dto.CommunityChatDto;
import io.github.yagogefaell.asaltamontes.community.repository.CommunityMemberRepository;
import io.github.yagogefaell.asaltamontes.community.repository.CommunityRepository;
import io.github.yagogefaell.asaltamontes.message.repository.ConversationParticipantRepository;
import io.github.yagogefaell.asaltamontes.message.repository.ConversationRepository;
import io.github.yagogefaell.asaltamontes.message.repository.MessageRepository;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import lombok.RequiredArgsConstructor;

/**
 * The chat of each community (T20), archived read only since T65c (D-052.6): a group conversation managed by the
 * community ({@code managed_by = COMMUNITY}, {@code archived_at} set by V54). Nothing creates one any more and nobody
 * joins it: its participants are the members it had, who keep reading the history from the settings of the community
 * («Chat archivado»). Leaving or being expelled still takes her out; the moderation can still delete messages.
 */
@Service
@RequiredArgsConstructor
public class CommunityChatService {

    private static final MessageKey NOT_FOUND = MessageKey.of("community.notFound");
    private static final MessageKey CANNOT_DELETE = MessageKey.of("message.community.cannotDelete");

    private final ConversationRepository conversationRepository;
    private final ConversationParticipantRepository participantRepository;
    private final MessageRepository messageRepository;
    private final CommunityRepository communityRepository;
    private final CommunityMemberRepository memberRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final CommunityModerationLogRepository moderationLogRepository;

    /**
     * The archived chat of a community she belongs to and is still in. Anyone else (not a member, expelled, joined
     * after the archive, or a community without one) gets the 404 of a missing community.
     */
    @Transactional(readOnly = true)
    public CommunityChatDto open(UUID communityPublicId, UserAccount user) {
        Long communityId = communityRepository.findIdByPublicId(communityPublicId).orElseThrow(() -> new NotFoundException(NOT_FOUND));
        boolean member = memberRepository.findStatus(communityId, user.getId())
                .filter(status -> status != MemberStatus.BANNED).isPresent();
        Long chatId = conversationRepository.findCommunityChatId(communityId).orElse(null);
        if (!member || chatId == null || !participantRepository.existsByConversationIdAndUserId(chatId, user.getId())) {
            throw new NotFoundException(NOT_FOUND);
        }
        return new CommunityChatDto(conversationRepository.findCommunityChatPublicId(communityId).orElseThrow());
    }

    /** Whether {@link #open} would give her the chat and it has something to read: the settings show «Chat archivado». */
    @Transactional(readOnly = true)
    public boolean hasArchivedChat(Long communityId, Long userId) {
        return participantRepository.hasArchivedCommunityChat(communityId, userId);
    }

    /** She left or was expelled: she is out of the chat and her sessions drop it from the list. */
    @Transactional
    public void removeMember(Long communityId, Long userId, String reason) {
        Long chatId = conversationRepository.findCommunityChatId(communityId).orElse(null);
        if (chatId != null && participantRepository.deleteByConversationIdAndUserId(chatId, userId) > 0) {
            conversationRepository.findCommunityChatPublicId(communityId)
                    .ifPresent(publicId -> eventPublisher.publishEvent(new ConversationRemovedEvent(userId, publicId, reason)));
        }
    }

    /** The community was renamed or changed its image: the chat shows the same. */
    @Transactional
    public void syncProfile(Community community) {
        conversationRepository.updateCommunityChatProfile(community.getId(), community.getName(), community.getImageUrl());
    }

    /** The community is deleted: its chat goes away with the messages, and every participant's list is updated. */
    @Transactional
    public void deleteChat(Long communityId) {
        Long chatId = conversationRepository.findCommunityChatId(communityId).orElse(null);
        if (chatId == null) {
            return;
        }
        UUID publicId = conversationRepository.findCommunityChatPublicId(communityId).orElseThrow();
        List<Long> participants = participantRepository.findUserIdsByConversationId(chatId);
        messageRepository.deleteByConversationId(chatId);
        participantRepository.deleteByConversationId(chatId);
        conversationRepository.deleteById(chatId);
        participants.forEach(userId -> eventPublisher.publishEvent(new ConversationRemovedEvent(userId, publicId, "REMOVED")));
    }

    /**
     * Moderation of the chat of a community (T20c): the owner and the moderators delete other members' messages.
     * Returns the id of the community, and 403 for anyone else or for a chat that no community manages.
     */
    @Transactional(readOnly = true)
    public Long requireModerator(Long conversationId, Long userId) {
        Long communityId = conversationRepository.findManagingCommunityId(conversationId)
                .orElseThrow(() -> new ForbiddenException(CANNOT_DELETE));
        if (!memberRepository.isModerator(communityId, userId)) {
            throw new ForbiddenException(CANNOT_DELETE);
        }
        return communityId;
    }

    /**
     * Same hierarchy as muting: a moderator deletes messages of plain members (or of someone who left), not those of the
     * owner or of other moderators; the owner deletes anyone's.
     */
    @Transactional(readOnly = true)
    public void requireCanDeleteFrom(Long communityId, Long actorId, Long authorId) {
        if (authorId == null || authorId.equals(actorId)) {
            return;
        }
        boolean actorIsOwner = memberRepository.isOwner(communityId, actorId);
        if (!actorIsOwner && memberRepository.isModerator(communityId, authorId)) {
            throw new ForbiddenException(MessageKey.of("message.community.deleteModeration.ownerOnly"));
        }
    }

    /**
     * Fills {@code authorRole} (T20e) in the messages of a chat that a community manages: one query for the whole page,
     * whatever its size. Other chats are returned as they are.
     */
    @Transactional(readOnly = true)
    public List<MessageDto> withAuthorRoles(Long conversationId, List<MessageDto> messages) {
        Collection<String> authors = messages.stream().map(MessageDto::senderUsername).filter(u -> u != null).distinct().toList();
        if (authors.isEmpty()) {
            return messages;
        }
        Long communityId = conversationRepository.findManagingCommunityId(conversationId).orElse(null);
        if (communityId == null) {
            return messages;
        }
        Map<String, CommunityRole> roles = new HashMap<>();
        memberRepository.findStaffRoles(communityId, authors).forEach(r -> roles.put(r.getUsername(), r.getRole()));
        if (roles.isEmpty()) {
            return messages;
        }
        return messages.stream()
                .map(m -> m.senderUsername() == null ? m : m.withAuthorRole(roles.get(m.senderUsername())))
                .toList();
    }

    /** The role badge of one author (T20e), for the message that is being sent. */
    @Transactional(readOnly = true)
    public CommunityRole authorRole(Long conversationId, String username) {
        return conversationRepository.findManagingCommunityId(conversationId)
                .flatMap(communityId -> memberRepository.findStaffRoles(communityId, List.of(username)).stream()
                        .map(CommunityMemberRepository.StaffRole::getRole).findFirst())
                .orElse(null);
    }

    /** Leaves a trace of a deleted message in the moderation log of the community. */
    @Transactional
    public void logMessageDeleted(Long communityId, Long actorId, Long authorId) {
        moderationLogRepository.save(new CommunityModerationLog(communityId, actorId, authorId, ModerationAction.MESSAGE_DELETED, null));
    }
}
