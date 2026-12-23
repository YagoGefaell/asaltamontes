package io.github.yagogefaell.asaltamontes.community.service;

import io.github.yagogefaell.asaltamontes.common.i18n.MessageKey;
import io.github.yagogefaell.asaltamontes.event.service.EventService;
import io.github.yagogefaell.asaltamontes.media.domain.MediaPurpose;
import io.github.yagogefaell.asaltamontes.media.service.MediaReferenceService;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.yagogefaell.asaltamontes.analytics.domain.ProductEventName;
import io.github.yagogefaell.asaltamontes.analytics.service.ProductEventRecorded;
import io.github.yagogefaell.asaltamontes.auth.service.VerifiedGuard;
import io.github.yagogefaell.asaltamontes.common.exceptions.ConflictException;
import io.github.yagogefaell.asaltamontes.common.exceptions.ForbiddenException;
import io.github.yagogefaell.asaltamontes.common.exceptions.NotFoundException;
import io.github.yagogefaell.asaltamontes.common.exceptions.TooManyRequestsException;
import io.github.yagogefaell.asaltamontes.community.repository.CommunityModerationLogRepository;
import io.github.yagogefaell.asaltamontes.common.pagination.SortWhitelist;
import io.github.yagogefaell.asaltamontes.community.domain.Community;
import io.github.yagogefaell.asaltamontes.community.domain.CommunityMember;
import io.github.yagogefaell.asaltamontes.community.domain.CommunityRole;
import io.github.yagogefaell.asaltamontes.community.domain.CommunityVisibility;
import io.github.yagogefaell.asaltamontes.community.domain.MemberStatus;
import io.github.yagogefaell.asaltamontes.community.dto.CommunityCaptainDto;
import io.github.yagogefaell.asaltamontes.community.dto.CommunityDetailsDto;
import io.github.yagogefaell.asaltamontes.community.dto.CommunityMemberDto;
import io.github.yagogefaell.asaltamontes.community.dto.CommunitySearchDto;
import io.github.yagogefaell.asaltamontes.community.dto.CreateCommunityDto;
import io.github.yagogefaell.asaltamontes.community.repository.CommunityJoinRequestRepository;
import io.github.yagogefaell.asaltamontes.community.repository.CommunityMemberRepository;
import io.github.yagogefaell.asaltamontes.common.identifier.UuidV7;
import io.github.yagogefaell.asaltamontes.community.repository.CommunityRepository;
import io.github.yagogefaell.asaltamontes.message.service.CommunityChatService;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;

@Service
public class CommunityService {

    // Allowed ?sort= of each listing, with the alias of its query (T14, BUG-012)
    private static final SortWhitelist COMMUNITY_SORT = new SortWhitelist(
            Map.of("name", "c.name", "memberCount", "c.memberCount", "createdAt", "c.createdAt"), "name");
    private static final SortWhitelist MEMBER_SORT = new SortWhitelist(
            Map.of("username", "u.username", "joinedAt", "cm.joinedAt"), "username");
    // T65a: the page lists a few; the rest are in the members list
    private static final int MAX_CAPTAINS = 10;

    private final CommunityRepository communityRepository;
    private final CommunityMemberRepository communityMemberRepository;
    private final MediaReferenceService mediaReferences;
    private final CommunityJoinRequestRepository joinRequestRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final CommunityModerationLogRepository moderationLogRepository;
    private final Duration joinRequestCooldown;
    private final CommunityChatService communityChat;
    private final EventService eventService;
    private final VerifiedGuard verifiedGuard;
    private final CommunityVerificationService verification;
    private final ZoneService zones;
    @jakarta.persistence.PersistenceContext
    private jakarta.persistence.EntityManager entityManager;

    /** What joining did: she is a member now, or her request waits for the moderation (private communities). */
    public enum JoinResult { JOINED, REQUESTED }

    public CommunityService(CommunityRepository communityRepository, CommunityMemberRepository communityMemberRepository,
                            MediaReferenceService mediaReferences, CommunityJoinRequestRepository joinRequestRepository,
                            ApplicationEventPublisher eventPublisher,
                            CommunityModerationLogRepository moderationLogRepository,
                            CommunityChatService communityChat, EventService eventService,
                            VerifiedGuard verifiedGuard, CommunityVerificationService verification, ZoneService zones,
                            @Value("${asaltamontes.community.join-request-cooldown:7d}") Duration joinRequestCooldown) {
        this.communityRepository = communityRepository;
        this.communityMemberRepository = communityMemberRepository;
        this.mediaReferences = mediaReferences;
        this.joinRequestRepository = joinRequestRepository;
        this.eventPublisher = eventPublisher;
        this.moderationLogRepository = moderationLogRepository;
        this.communityChat = communityChat;
        this.eventService = eventService;
        this.verifiedGuard = verifiedGuard;
        this.verification = verification;
        this.zones = zones;
        this.joinRequestCooldown = joinRequestCooldown;
    }
    
    @Transactional
    public Community create(CreateCommunityDto request, UserAccount currentUser) {
        verifiedGuard.require(currentUser);
        String name = SlugGenerator.requireValidName(request.name());
        if (communityRepository.existsByNameIgnoreCase(name)) {
            throw new ConflictException(MessageKey.of("community.name.taken"));
        }

        // The creator becomes OWNER, so she may set the cover; the image must be hers
        MediaReferenceService.Linked cover = mediaReferences.link(request.coverMediaId(), request.imageUrl(),
                MediaPurpose.COMMUNITY_COVER, currentUser.getId(), null);

        Community community = new Community(
            name,
            uniqueSlug(name),
            request.description(),
            cover.url(),
            currentUser
        );
        community.setCoverMediaId(cover.mediaId());
        if (request.visibility() != null) {
            community.setVisibility(request.visibility());
        }
        // D-081: no community without place, also for callers that skip the bean validation; its zone comes from it
        zones.applyPlace(community, request.place());

        community = communityRepository.save(community);

        CommunityMember communityMember = new CommunityMember(community, currentUser, CommunityRole.OWNER);
        communityMemberRepository.saveAndFlush(communityMember);

        return community;
    }

    /** "trail-vigo", or "trail-vigo-2", "-3"… if taken (the unique constraint is the last word on races). */
    private String uniqueSlug(String name) {
        String base = SlugGenerator.slugify(name);
        String slug = base;
        for (int suffix = 2; communityRepository.existsBySlug(slug); suffix++) {
            slug = base + "-" + suffix;
        }
        return slug;
    }

    /** All communities, or those whose name contains {@code query} (case-insensitive). */
    public Page<CommunitySearchDto> getAllCommunities(UserAccount currentUser, String query, String city, String province,
                                                      Pageable pageable) {
        String pattern = query == null || query.isBlank() ? "%" : likePattern(query);
        return communityRepository.searchCommunities(currentUser.getId(), pattern, lowerOrEmpty(city), lowerOrEmpty(province),
                COMMUNITY_SORT.apply(pageable));
    }

    // "" means "any" (a null parameter would have no type for PostgreSQL)
    private static String lowerOrEmpty(String value) {
        return value == null ? "" : SlugGenerator.normalizeName(value).toLowerCase(Locale.ROOT);
    }

    // %, _ and \ typed by the user are searched literally
    private static String likePattern(String query) {
        String escaped = SlugGenerator.normalizeName(query).toLowerCase(Locale.ROOT)
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
        return "%" + escaped + "%";
    }

    /** By slug; links shared before T14 used the name, which still works. */
    public CommunityDetailsDto getCommunity(String slugOrName, UserAccount currentUser) {
        CommunityDetailsDto details = communityRepository.findCommunityBySlug(slugOrName, currentUser.getId())
            .or(() -> communityRepository.findCommunityByName(SlugGenerator.normalizeName(slugOrName), currentUser.getId()))
            .orElseThrow(() -> new NotFoundException(MessageKey.of("community.notFound")));
        Long communityId = communityRepository.findIdByPublicId(details.id())
            .orElseThrow(() -> new NotFoundException(MessageKey.of("community.notFound")));
        // T65a: an expelled user is kept out of everything of the community (D-078): no captains
        boolean banned = details.role() == null && communityMemberRepository.findStatus(communityId, currentUser.getId())
            .filter(status -> status == MemberStatus.BANNED).isPresent();
        if (banned) {
            return details.withPage(List.of());
        }
        // Who runs it; in a private community, only its members see who is in it (BUG-066), captains included
        boolean member = details.role() != null;
        var captains = details.visibility() != CommunityVisibility.PRIVATE || member
            ? communityRepository.findCaptains(communityId, currentUser.getId(), PageRequest.of(0, MAX_CAPTAINS))
            : List.<CommunityCaptainDto>of();
        return details.withPage(captains);
    }

    /** T66: where a merged community went, by its old slug; empty for any other slug. */
    public java.util.Optional<String> mergedIntoSlug(String slug) {
        return communityRepository.findMergedIntoSlug(slug);
    }

    /**
     * Members of the community other than the caller. Only members who are not banned may see them (BUG-066):
     * anyone else gets the same 404 as for a community that does not exist, so it does not reveal which ones exist.
     */
    public Page<CommunityMemberDto> getCommunityMembersExcept(UUID communityPublicId, UserAccount currentUser, Pageable pageable) {
        Long communityId = communityRepository.findIdByPublicId(communityPublicId)
                .filter(id -> communityMemberRepository.findStatus(id, currentUser.getId())
                        .filter(status -> status != MemberStatus.BANNED).isPresent())
                .orElseThrow(() -> new NotFoundException(MessageKey.of("community.notFound")));
        Page<CommunityMemberDto> members = communityRepository.findMembersExcept(communityId, currentUser.getId(), MEMBER_SORT.apply(pageable));
        // Banned members are not listed; the muted mark is only for the moderation (BUG-067)
        return communityMemberRepository.isModerator(communityId, currentUser.getId())
                ? members
                : members.map(CommunityMemberDto::withoutStatus);
    }

    /** Whether the user created the community; 404 if it does not exist (BUG-014). */
    public boolean isOwner(UUID communityPublicId, UserAccount currentUser) {
        return isOwner(internalId(communityPublicId), currentUser);
    }

    private boolean isOwner(Long communityId, UserAccount currentUser) {
        // By role, not by creator: the ownership can be transferred (T19)
        return communityMemberRepository.isOwner(communityId, currentUser.getId());
    }

    @Transactional
    public JoinResult joinCommunity(UUID communityPublicId, UserAccount currentUser) {
        // Shared lock (BUG-152, BUG-161): a delete or a merge in progress holds the row; once it commits the community
        // is not found, so no member or request (requestToJoin runs under this lock) lands in the empty one
        Long communityId = communityRepository.findForShareByPublicId(communityPublicId)
                .orElseThrow(() -> new NotFoundException(MessageKey.of("community.notFound"))).getId();
        communityMemberRepository.findStatus(communityId, currentUser.getId()).ifPresent(status -> {
            if (status == MemberStatus.BANNED) {
                // The message is neutral, but the 403 (vs 201/409) does tell her she is banned; accepted by Yago (BUG-067)
                throw new ForbiddenException(MessageKey.of("community.join.notAllowed"));
            }
            throw new ConflictException(MessageKey.of("community.join.already"));
        });

        Community community = communityRepository.getReferenceById(communityId);
        if (community.getVisibility() == CommunityVisibility.PRIVATE) {
            requestToJoin(community, currentUser);
            return JoinResult.REQUESTED;
        }
        // BUG-181: a request left on a public community (BUG-182: brought by a merge) is settled by her joining: no second notice
        joinRequestRepository.deleteRequest(communityId, currentUser.getId());
        CommunityMember communityMember = new CommunityMember(community, currentUser);
        if (communityMemberRepository.hasMute(communityId, currentUser.getId())) {
            communityMember.setStatus(MemberStatus.MUTED);
        }
        communityMemberRepository.saveAndFlush(communityMember);
        communityRepository.incrementMemberCount(communityId);
        // T69a
        eventPublisher.publishEvent(new ProductEventRecorded(ProductEventName.COMUNIDAD_UNIDA, currentUser.getId(), null,
                communityId, ProductEventRecorded.props("via", "DIRECT")));
        return JoinResult.JOINED;
    }

    /** Idempotent: asking twice leaves one request and notifies the staff once. */
    private void requestToJoin(Community community, UserAccount requester) {
        requireRejectionCooldownOver(community.getId(), requester.getId());
        int inserted = joinRequestRepository.insertIfAbsent(UuidV7.next(), community.getId(), requester.getId(), Instant.now());
        if (inserted > 0) {
            eventPublisher.publishEvent(new JoinRequested(community.getSlug(), community.getName(), requester.getId(),
                    communityMemberRepository.findStaffUserIds(community.getId())));
        }
    }

    /** After a rejection she must wait (T19, {@code asaltamontes.community.join-request-cooldown}): 429 with Retry-After. */
    private void requireRejectionCooldownOver(Long communityId, Long userId) {
        if (joinRequestCooldown.isZero() || joinRequestCooldown.isNegative()) {
            return;
        }
        moderationLogRepository.findLastRejection(communityId, userId).ifPresent(rejectedAt -> {
            Instant now = Instant.now();
            Instant until = rejectedAt.plus(joinRequestCooldown);
            if (until.isAfter(now)) {
                long seconds = Math.max(1, Duration.between(now, until).toSeconds() + 1);
                long days = (seconds + 86_399) / 86_400;
                throw new TooManyRequestsException(MessageKey.of(days == 1 ? "community.join.cooldown.one" : "community.join.cooldown.other",
                        String.valueOf(days)), seconds);
            }
        });
    }

    @Transactional
    public void leaveCommunity(UUID communityPublicId, UserAccount currentUser) {
        Long communityId = internalId(communityPublicId);
        // A muted member may leave; her silence stays in community_mutes and applies again if she returns (T20c)
        long rowsDeleted = communityMemberRepository.removeMember(communityId, currentUser.getId());

        if (rowsDeleted == 0) {
            // Not a member: leaving withdraws a pending request, if she has one
            if (joinRequestRepository.deleteRequest(communityId, currentUser.getId()) > 0) {
                return;
            }
            throw new NotFoundException(MessageKey.of("community.member.not"));
        }
        communityRepository.decrementMemberCount(communityId);
        communityChat.removeMember(communityId, currentUser.getId(), "LEFT");
        // Same as an expulsion: no place left in its members-only events (BUG-074)
        eventService.withdrawFromCommunityEvents(communityId, currentUser.getId(), false);
    }

    @Transactional
    public void deleteCommunity(UUID communityPublicId, UserAccount currentUser) {
        Long communityId = internalId(communityPublicId);
        if (!isOwner(communityId, currentUser)) {
            throw new ForbiddenException(MessageKey.of("community.delete.ownerOnly"));
        }
        retire(communityId, true);
    }

    /**
     * BUG-152 (Yago, 2026-12-07): deleting a community, by its owner or by the moderation panel. Under its row lock, so no
     * event can be created in it meanwhile: its events not over are cancelled with notice, its chat goes, and the row
     * stays hidden with only its bans (see {@link CommunityRepository#markDeleted}). The past events keep pointing at it:
     * a members-only one is still seen only by whoever was in it, never by anyone new, and the expelled stay out.
     */
    private void retire(Long communityId, boolean freeName) {
        Community locked = communityRepository.lockById(communityId).orElseThrow(() -> new NotFoundException(MessageKey.of("community.notFound")));
        // Deleted or merged by someone else while waiting for the lock
        if (locked.getDeletedAt() != null || locked.getMergedIntoId() != null) {
            throw new NotFoundException(MessageKey.of("community.notFound"));
        }
        eventService.releaseCommunityEvents(communityId);
        communityChat.deleteChat(communityId);
        communityMemberRepository.deleteAllButBanned(communityId);
        communityRepository.markDeleted(communityId, freeName);
    }

    /**
     * Account deletion (T24c), inside the purge transaction: she leaves every community. A community she owns goes to a
     * moderator (else the oldest member); if nobody else is left it is deleted with its chat. Her ban records go too.
     */
    @Transactional
    public void withdrawAccount(Long userId) {
        for (Long communityId : communityMemberRepository.findCommunityIdsOf(userId)) {
            Community locked = communityRepository.lockById(communityId).orElse(null);
            if (locked == null) {
                continue;
            }
            CommunityMember member = communityMemberRepository.findByCommunityIdAndUserAccountId(communityId, userId).orElse(null);
            if (member == null) {
                continue;
            }
            if (member.getStatus() == MemberStatus.BANNED) {
                communityMemberRepository.deleteRow(communityId, userId);
                continue;
            }
            if (member.getRole() == CommunityRole.OWNER) {
                var successors = communityMemberRepository.findSuccessors(communityId, userId, org.springframework.data.domain.Limit.of(1));
                if (successors.isEmpty()) {
                    // Her row is managed and points at the community that is about to be removed: it must not reach the flush
                    entityManager.detach(member);
                    // As if she deleted it herself: its name is freed (BUG-152)
                    retire(communityId, true);
                    continue;
                }
                CommunityMember next = successors.get(0);
                verification.revokeIfVerified(locked, userId);
                next.setRole(CommunityRole.OWNER);
                next.setStatus(MemberStatus.ACTIVE);
                communityMemberRepository.removeMute(communityId, next.getUserAccount().getId());
                moderationLogRepository.save(new io.github.yagogefaell.asaltamontes.community.domain.CommunityModerationLog(communityId, userId, next.getUserAccount().getId(),
                        io.github.yagogefaell.asaltamontes.community.domain.ModerationAction.TRANSFER_OWNERSHIP, "Cuenta eliminada"));
                communityMemberRepository.saveAndFlush(next);
            }
            communityMemberRepository.deleteRow(communityId, userId);
            communityRepository.decrementMemberCount(communityId);
            communityChat.removeMember(communityId, userId, "LEFT");
        }
    }

    /** Removal by the moderation panel (T23c), after its permission check; the same steps as the owner deleting it. False if it is gone. */
    @Transactional
    public boolean removeForModeration(Long communityId) {
        // A deleted or merged one is gone already
        if (communityRepository.findById(communityId).filter(c -> c.getDeletedAt() == null && c.getMergedIntoId() == null).isEmpty()) {
            return false;
        }
        retire(communityId, false);
        return true;
    }

    /** Internal id of a community given by its public id (D-021); 404 if it does not exist. */
    private Long internalId(UUID communityPublicId) {
        return communityRepository.findIdByPublicId(communityPublicId)
                .orElseThrow(() -> new NotFoundException(MessageKey.of("community.notFound")));
    }
}
