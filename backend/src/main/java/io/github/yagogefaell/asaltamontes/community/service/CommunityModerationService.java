package io.github.yagogefaell.asaltamontes.community.service;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.JsonNode;

import io.github.yagogefaell.asaltamontes.analytics.domain.ProductEventName;
import io.github.yagogefaell.asaltamontes.analytics.service.ProductEventRecorded;
import io.github.yagogefaell.asaltamontes.common.exceptions.BadRequestException;
import io.github.yagogefaell.asaltamontes.common.exceptions.ConflictException;
import io.github.yagogefaell.asaltamontes.common.exceptions.ForbiddenException;
import io.github.yagogefaell.asaltamontes.common.exceptions.NotFoundException;
import io.github.yagogefaell.asaltamontes.common.i18n.MessageKey;
import io.github.yagogefaell.asaltamontes.common.pagination.OpaqueCursor;
import io.github.yagogefaell.asaltamontes.community.domain.Community;
import io.github.yagogefaell.asaltamontes.community.domain.CommunityMember;
import io.github.yagogefaell.asaltamontes.community.domain.CommunityModerationLog;
import io.github.yagogefaell.asaltamontes.community.domain.CommunityRole;
import io.github.yagogefaell.asaltamontes.community.domain.CommunityVisibility;
import io.github.yagogefaell.asaltamontes.community.domain.MemberStatus;
import io.github.yagogefaell.asaltamontes.community.domain.ModerationAction;
import io.github.yagogefaell.asaltamontes.community.dto.BannedMemberDto;
import io.github.yagogefaell.asaltamontes.community.dto.CommunityDetailsDto;
import io.github.yagogefaell.asaltamontes.community.dto.CursorPageDto;
import io.github.yagogefaell.asaltamontes.community.dto.JoinRequestDto;
import io.github.yagogefaell.asaltamontes.community.dto.ModerationLogEntryDto;
import io.github.yagogefaell.asaltamontes.community.repository.CommunityJoinRequestRepository;
import io.github.yagogefaell.asaltamontes.community.repository.CommunityMemberRepository;
import io.github.yagogefaell.asaltamontes.community.repository.CommunityModerationLogRepository;
import io.github.yagogefaell.asaltamontes.community.repository.CommunityRepository;
import io.github.yagogefaell.asaltamontes.event.service.EventService;
import io.github.yagogefaell.asaltamontes.media.domain.MediaPurpose;
import io.github.yagogefaell.asaltamontes.media.service.MediaCleanupService;
import io.github.yagogefaell.asaltamontes.message.service.CommunityChatService;
import io.github.yagogefaell.asaltamontes.media.service.MediaReferenceService;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import io.github.yagogefaell.asaltamontes.user.repository.UserAccountRepository;
import lombok.RequiredArgsConstructor;

/**
 * Moderation of a community (T19): edit, roles, mute, expel ("Expulsadas") and readmit, ownership transfer, requests
 * to join a private community, and the moderation log.
 *
 * <p>Rules: only the owner and the moderators act, and anyone else (also a banned moderator) gets the same 404 as for
 * a community that does not exist. The owner can act on everybody but herself; a moderator only on plain members.
 * The owner can never be expelled or muted. Every action is written to the log in the same transaction and, when it
 * changes who counts as a member (expel, readmit, accept), {@code memberCount} moves in that same transaction.
 * The member row is locked while it changes, so two moderators acting at once cannot count one expulsion twice.
 */
@Service
@RequiredArgsConstructor
public class CommunityModerationService {

    public static final int MAX_PAGE = 50;
    public static final int DEFAULT_PAGE = 20;

    private static final MessageKey NOT_FOUND = MessageKey.of("community.notFound");
    private static final MessageKey NO_MEMBER = MessageKey.of("community.member.notFound");
    private static final int NAME_MAX = SlugGenerator.NAME_MAX;
    private static final int DESCRIPTION_MAX = 500;
    private static final int PLACE_MAX = 80;
    private static final int ACCEPT_BATCH = 200;

    private final CommunityRepository communityRepository;
    private final CommunityMemberRepository memberRepository;
    private final CommunityModerationLogRepository logRepository;
    private final CommunityJoinRequestRepository joinRequestRepository;
    private final UserAccountRepository userAccountRepository;
    private final MediaReferenceService mediaReferences;
    private final MediaCleanupService mediaCleanup;
    private final ApplicationEventPublisher eventPublisher;
    private final CommunityChatService communityChat;
    private final EventService eventService;
    private final CommunityVerificationService verification;
    private final ZoneService zones;
    private final io.github.yagogefaell.asaltamontes.community.repository.ZoneRepository zoneRepository;
    private final io.github.yagogefaell.asaltamontes.admin.repository.AdminAuditLogRepository adminAuditLog;

    // ---- Edit the community ----

    /**
     * T75 (D-077): the administration renames a community and its seal stays («Oficial Asaltamontes» is the
     * association's decision, unlike a rename by its owner). Needed for the merge of Vigo (D-052.16). The slug does not
     * change, as on any rename; it goes to admin_audit_log.
     */
    @Transactional
    public void renameByAdmin(UserAccount actor, String slug, String rawName) {
        if (actor == null || actor.getRole() != io.github.yagogefaell.asaltamontes.user.domain.UserAccountRole.ADMIN) {
            throw new ForbiddenException(MessageKey.of("error.forbiddenShort"));
        }
        Long communityId = communityRepository.findIdBySlug(slug).orElseThrow(() -> new NotFoundException(NOT_FOUND));
        Community community = communityRepository.lockById(communityId).orElseThrow(() -> new NotFoundException(NOT_FOUND));
        String name = SlugGenerator.requireValidName(rawName);
        if (name.equals(community.getName())) {
            return;
        }
        if (!name.equalsIgnoreCase(community.getName()) && communityRepository.existsByNameIgnoreCase(name)) {
            throw new ConflictException(MessageKey.of("community.name.taken"));
        }
        String previous = community.getName();
        community.setName(name);
        communityRepository.save(community);
        communityChat.syncProfile(community);
        io.github.yagogefaell.asaltamontes.admin.domain.AdminAuditLog entry = new io.github.yagogefaell.asaltamontes.admin.domain.AdminAuditLog();
        entry.setActorId(actor.getId());
        entry.setAction(io.github.yagogefaell.asaltamontes.admin.domain.AdminAction.COMMUNITY_RENAMED);
        entry.setTargetType(io.github.yagogefaell.asaltamontes.report.domain.ReportTargetType.COMMUNITY);
        entry.setTargetPublicId(community.getPublicId());
        entry.setNote(previous + " → " + name);
        adminAuditLog.save(entry);
    }

    /**
     * PATCH (D-020): an absent field stays, an explicit null clears it if optional. The owner and the moderators edit
     * name, description, image and place; only the owner changes the visibility. The slug does not change on rename,
     * so shared links keep working.
     */
    @Transactional
    public CommunityDetailsDto update(String ref, JsonNode body, UserAccount user) {
        if (body == null || !body.isObject()) {
            throw new BadRequestException(MessageKey.of("error.request.invalid"));
        }
        Long communityId = resolve(ref);
        CommunityMember actor = requireStaff(communityId, user);
        Community community = communityRepository.lockById(communityId).orElseThrow(() -> new NotFoundException(NOT_FOUND));
        List<String> changed = new ArrayList<>();

        if (body.has("name")) {
            String name = SlugGenerator.requireValidName(requiredText(body, "name", NAME_MAX));
            if (!name.equalsIgnoreCase(community.getName()) && communityRepository.existsByNameIgnoreCase(name)) {
                throw new ConflictException(MessageKey.of("community.name.taken"));
            }
            if (!name.equals(community.getName())) {
                community.setName(name);
                // Any change of name, also of case, costs the seal (T33)
                verification.revokeIfVerified(community, user.getId());
                changed.add("name");
            }
        }
        if (body.has("description")) {
            community.setDescription(optionalText(body, "description", DESCRIPTION_MAX));
            changed.add("description");
        }
        if (body.has("place")) {
            // D-081: any captain changes its town; the zone follows. It cannot go back to none
            zones.applyPlace(community, place(body.get("place")));
            changed.add("place");
        } else {
            if (body.has("city")) {
                String city = optionalText(body, "city", PLACE_MAX);
                if (!java.util.Objects.equals(city, community.getCity())) {
                    // The text alone no longer names the town of the centre: the place goes, the zone stays (D-081)
                    community.setLatitude(null);
                    community.setLongitude(null);
                    community.setCountry(null);
                }
                community.setCity(city);
                changed.add("city");
            }
            if (body.has("province")) {
                community.setProvince(optionalText(body, "province", PLACE_MAX));
                changed.add("province");
            }
        }
        if (body.has("visibility")) {
            CommunityVisibility visibility = visibility(body.get("visibility"));
            if (visibility != community.getVisibility()) {
                if (actor.getRole() != CommunityRole.OWNER) {
                    throw new ForbiddenException(MessageKey.of("community.visibility.ownerOnly"));
                }
                community.setVisibility(visibility);
                if (visibility == CommunityVisibility.PUBLIC) {
                    // The counter goes up in the database; the locked row in memory follows, or saving it would undo that
                    community.setMemberCount(community.getMemberCount() + acceptAllRequests(communityId, user));
                }
                changed.add("visibility");
            }
        }
        if (body.has("eventVisibility")) {
            // T94 (D-075): who sees the events of the community; only the owner, like its own visibility
            io.github.yagogefaell.asaltamontes.event.domain.EventVisibility eventVisibility = eventVisibility(body.get("eventVisibility"));
            if (eventVisibility != community.getEventVisibility()) {
                if (actor.getRole() != CommunityRole.OWNER) {
                    throw new ForbiddenException(MessageKey.of("community.eventVisibility.ownerOnly"));
                }
                community.setEventVisibility(eventVisibility);
                eventPublisher.publishEvent(new CommunityEventVisibilityChanged(communityId, eventVisibility));
                changed.add("eventVisibility");
            }
        }
        if (body.has("membersOpenEvents")) {
            // T95: whether any member may open one of its events to everyone; only the owner, like eventVisibility
            if (!body.get("membersOpenEvents").isBoolean()) {
                throw new BadRequestException(MessageKey.of("community.membersOpenEvents.boolean"));
            }
            boolean open = body.get("membersOpenEvents").asBoolean();
            if (open != community.isMembersOpenEvents()) {
                if (actor.getRole() != CommunityRole.OWNER) {
                    throw new ForbiddenException(MessageKey.of("community.membersOpenEvents.ownerOnly"));
                }
                community.setMembersOpenEvents(open);
                changed.add("membersOpenEvents");
            }
        }
        // "chatEnabled" is no longer a setting (T65c: the community chat is archived); old clients may still send it
        if (body.has("coverMediaId") || body.has("imageUrl")) {
            linkCover(community, body, user);
            changed.add("image");
        }

        if (!changed.isEmpty()) {
            communityRepository.save(community);
            communityChat.syncProfile(community);
            log(communityId, user.getId(), null, ModerationAction.COMMUNITY_UPDATED, String.join(",", changed));
        }
        return details(community, actor);
    }

    private void linkCover(Community community, JsonNode body, UserAccount user) {
        UUID previous = community.getCoverMediaId();
        String legacyExternal = previous == null ? community.getImageUrl() : null;
        UUID mediaId = null;
        if (body.hasNonNull("coverMediaId")) {
            try {
                mediaId = UUID.fromString(body.get("coverMediaId").asText());
            } catch (IllegalArgumentException e) {
                throw new BadRequestException(MessageKey.of("community.image.invalidId"));
            }
        }
        String url = body.hasNonNull("imageUrl") ? body.get("imageUrl").asText() : null;
        if (url != null && url.length() > 255) {
            throw new BadRequestException(MessageKey.of("validation.imageUrl.size"));
        }
        MediaReferenceService.Linked cover = mediaReferences.link(mediaId, url, MediaPurpose.COMMUNITY_COVER, user.getId(), legacyExternal);
        community.setCoverMediaId(cover.mediaId());
        community.setImageUrl(cover.url());
        if (previous != null && !previous.equals(cover.mediaId())) {
            mediaCleanup.deleteIfUnreferenced(previous, null);
        }
    }

    private CommunityDetailsDto details(Community c, CommunityMember actor) {
        return new CommunityDetailsDto(c.getPublicId(), c.getName(), c.getSlug(), c.getDescription(), c.getImageUrl(),
                actor.getRole(), c.getMemberCount(), c.getVisibility(), c.getCity(), c.getProvince(), false, c.getVerifiedAt() != null,
                c.getEventVisibility(), c.isMembersOpenEvents(),
                communityChat.hasArchivedChat(c.getId(), actor.getUserAccount().getId()),
                c.getZoneId() == null ? null : zoneRepository.findById(c.getZoneId())
                        .map(z -> new io.github.yagogefaell.asaltamontes.community.dto.ZoneDto(z.getSlug(), z.getName(), z.getCountry()))
                        .orElse(null),
                CommunityDetailsDto.place(c.getCity(), c.getProvince(), c.getCountry(), c.getLatitude(), c.getLongitude()));
    }

    // ---- Roles, mute, ban, ownership ----

    /** Owner only. {@code role} is MODERATOR or MEMBER. */
    @Transactional
    public void changeRole(UUID communityPublicId, String username, CommunityRole role, UserAccount user) {
        Long communityId = internalId(communityPublicId);
        if (role != CommunityRole.MODERATOR && role != CommunityRole.MEMBER) {
            throw new BadRequestException(MessageKey.of("community.role.invalid"));
        }
        Acting acting = lockActingPair(communityId, user, username);
        if (acting.actor().getRole() != CommunityRole.OWNER) {
            throw new ForbiddenException(MessageKey.of("community.role.ownerOnly"));
        }
        CommunityMember target = acting.target();
        rejectSelfOrOwner(target, user, MessageKey.of("community.role.ownerFixed"));
        requireNotBanned(target);
        if (target.getRole() == role) {
            return;
        }
        target.setRole(role);
        // T76: a designation from the panel goes with the role; a new promotion by the owner is hers, not the panel's
        target.setDesignatedAt(null);
        log(communityId, user.getId(), target.getUserAccount().getId(),
                role == CommunityRole.MODERATOR ? ModerationAction.PROMOTE : ModerationAction.DEMOTE, null);
    }

    @Transactional
    public void mute(UUID communityPublicId, String username, String reason, UserAccount user) {
        setMuted(communityPublicId, username, reason, user, true);
    }

    @Transactional
    public void unmute(UUID communityPublicId, String username, UserAccount user) {
        setMuted(communityPublicId, username, null, user, false);
    }

    private void setMuted(UUID communityPublicId, String username, String reason, UserAccount user, boolean muted) {
        Long communityId = internalId(communityPublicId);
        CommunityMember target = lockActingPair(communityId, user, username).target();
        authorize(communityId, user, target, MessageKey.of("community.mute.owner"));
        requireNotBanned(target);
        MemberStatus wanted = muted ? MemberStatus.MUTED : MemberStatus.ACTIVE;
        if (target.getStatus() == wanted) {
            // Keeps the record of the silence in line with the status
            if (muted) {
                memberRepository.addMute(communityId, target.getUserAccount().getId());
            } else {
                memberRepository.removeMute(communityId, target.getUserAccount().getId());
            }
            return;
        }
        target.setStatus(wanted);
        if (muted) {
            memberRepository.addMute(communityId, target.getUserAccount().getId());
        } else {
            memberRepository.removeMute(communityId, target.getUserAccount().getId());
        }
        log(communityId, user.getId(), target.getUserAccount().getId(),
                muted ? ModerationAction.MUTE : ModerationAction.UNMUTE, cleanReason(reason));
    }

    /**
     * Expels a member: BANNED, back to a plain member role (so a readmission does not return her powers), out of the
     * count (same transaction) and in the log with the reason. Repeating it changes nothing.
     */
    @Transactional
    public void ban(UUID communityPublicId, String username, String reason, UserAccount user) {
        Long communityId = internalId(communityPublicId);
        Acting acting = lockActingPair(communityId, user, username);
        CommunityMember target = acting.target();
        authorize(communityId, user, target, MessageKey.of("community.ban.owner"));
        if (target.getStatus() == MemberStatus.BANNED) {
            return;
        }
        target.setStatus(MemberStatus.BANNED);
        target.setRole(CommunityRole.MEMBER);
        target.setDesignatedAt(null);
        // Kept for the hierarchy: whoever the owner expels, a moderator cannot readmit
        target.setBannedBy(user.getId());
        target.setBannedByRole(acting.actor().getRole());
        communityRepository.decrementMemberCount(communityId);
        // Expelled: out of the chat too
        communityChat.removeMember(communityId, target.getUserAccount().getId(), "REMOVED");
        // And out of its events, public ones too: place freed, waitlist promoted, out of their chats (BUG-074, BUG-160)
        eventService.withdrawFromCommunityEvents(communityId, target.getUserAccount().getId(), true);
        log(communityId, user.getId(), target.getUserAccount().getId(), ModerationAction.BAN, cleanReason(reason));
    }

    /**
     * Readmits an expelled member as an active one (back in the count, same transaction). Not banned: 404. Whoever the
     * owner expelled can only be readmitted by the owner; the owner can readmit anyone.
     */
    @Transactional
    public void unban(UUID communityPublicId, String username, UserAccount user) {
        Long communityId = internalId(communityPublicId);
        Acting acting = lockActingPair(communityId, user, username);
        CommunityMember target = acting.target();
        if (target.getStatus() != MemberStatus.BANNED) {
            throw new NotFoundException(NO_MEMBER);
        }
        if (target.getBannedByRole() == CommunityRole.OWNER && acting.actor().getRole() != CommunityRole.OWNER) {
            throw new ForbiddenException(MessageKey.of("community.readmit.ownerOnly"));
        }
        // Readmitted, but a silence she had before still applies
        target.setStatus(memberRepository.hasMute(communityId, target.getUserAccount().getId())
                ? MemberStatus.MUTED : MemberStatus.ACTIVE);
        target.setBannedBy(null);
        target.setBannedByRole(null);
        communityRepository.incrementMemberCount(communityId);
        log(communityId, user.getId(), target.getUserAccount().getId(), ModerationAction.UNBAN, null);
    }

    /** Owner only: the target becomes OWNER and the previous owner a moderator. */
    @Transactional
    public void transferOwnership(UUID communityPublicId, String username, UserAccount user) {
        Long communityId = internalId(communityPublicId);
        Acting acting = lockActingPair(communityId, user, username);
        if (acting.actor().getRole() != CommunityRole.OWNER) {
            throw new ForbiddenException(MessageKey.of("community.transfer.ownerOnly"));
        }
        CommunityMember target = acting.target();
        rejectSelfOrOwner(target, user, MessageKey.of("community.owner.alreadyYou"));
        requireNotBanned(target);
        // The seal belongs to the owner it was granted to (T33)
        verification.revokeIfVerified(communityRepository.lockById(communityId).orElseThrow(() -> new NotFoundException(NOT_FOUND)), user.getId());
        target.setRole(CommunityRole.OWNER);
        target.setStatus(MemberStatus.ACTIVE);
        memberRepository.removeMute(communityId, target.getUserAccount().getId());
        acting.actor().setRole(CommunityRole.MODERATOR);
        log(communityId, user.getId(), target.getUserAccount().getId(), ModerationAction.TRANSFER_OWNERSHIP, null);
    }

    // ---- Requests to join ----

    @Transactional
    public void approveRequest(UUID communityPublicId, String username, UserAccount user) {
        decide(communityPublicId, username, user, true);
    }

    @Transactional
    public void rejectRequest(UUID communityPublicId, String username, UserAccount user) {
        decide(communityPublicId, username, user, false);
    }

    private void decide(UUID communityPublicId, String username, UserAccount staff, boolean approve) {
        Long communityId = internalId(communityPublicId);
        requireStaff(communityId, staff);
        UserAccount requester = userAccountRepository.findByUsernameIgnoreCase(username)
                .orElseThrow(() -> new NotFoundException(MessageKey.of("request.notFound")));
        if (resolveRequest(communityId, staff, requester, approve) < 0) {
            throw new NotFoundException(MessageKey.of("request.notFound"));
        }
    }

    /**
     * BUG-181 (Yago): a community that goes public accepts its pending requests, each one as if the owner accepted it
     * (member, counter, log, «aceptada» notice). In batches, under the row lock that /join also takes, so no new
     * request slips in; requests from inactive accounts, which no moderator sees, just go.
     */
    private int acceptAllRequests(Long communityId, UserAccount owner) {
        int joined = 0;
        List<Long> batch;
        while (!(batch = joinRequestRepository.findAcceptableRequesterIds(communityId, Limit.of(ACCEPT_BATCH))).isEmpty()) {
            for (UserAccount requester : userAccountRepository.findAllById(batch)) {
                joined += Math.max(0, resolveRequest(communityId, owner, requester, true));
            }
        }
        joinRequestRepository.deleteAllByCommunity(communityId);
        return joined;
    }

    /**
     * BUG-182: a merge into a public community accepts the requests it brings, as going public does (BUG-181). The
     * caller holds the row lock and recalculates the counter; {@code ownerId} is who the «aceptada» notice names.
     */
    int acceptAllRequests(Long communityId, Long ownerId) {
        return acceptAllRequests(communityId, userAccountRepository.getReferenceById(ownerId));
    }

    /** -1 when the request is no longer there, otherwise how many members it added (0 or 1). */
    private int resolveRequest(Long communityId, UserAccount staff, UserAccount requester, boolean approve) {
        // The delete says who decides first: a second moderator at the same moment finds nothing
        if (joinRequestRepository.deleteRequest(communityId, requester.getId()) == 0) {
            return -1;
        }
        int joinedCount = 0;
        Community community = communityRepository.getReferenceById(communityId);
        if (approve && memberRepository.findByCommunityIdAndUserAccountId(communityId, requester.getId()).isEmpty()) {
            CommunityMember joined = new CommunityMember(community, requester);
            if (memberRepository.hasMute(communityId, requester.getId())) {
                joined.setStatus(MemberStatus.MUTED);
            }
            memberRepository.saveAndFlush(joined);
            communityRepository.incrementMemberCount(communityId);
            joinedCount = 1;
            // T69a: she is the one who joined, not the captain who approved
            eventPublisher.publishEvent(new ProductEventRecorded(ProductEventName.COMUNIDAD_UNIDA, requester.getId(), null,
                    communityId, ProductEventRecorded.props("via", "REQUEST")));
        }
        log(communityId, staff.getId(), requester.getId(),
                approve ? ModerationAction.REQUEST_APPROVED : ModerationAction.REQUEST_REJECTED, null);
        eventPublisher.publishEvent(new JoinRequestDecided(community.getSlug(), community.getName(), staff.getId(),
                requester.getId(), approve));
        return joinedCount;
    }

    @Transactional(readOnly = true)
    public CursorPageDto<JoinRequestDto> requests(UUID communityPublicId, UserAccount user, String before, int limit) {
        Long communityId = internalId(communityPublicId);
        requireStaff(communityId, user);
        // Deciding a request deletes its row, so the position comes from the token itself, not from the row (BUG-180)
        return page(before, limit, OpaqueCursor.JOIN_REQUEST,
                cursor -> java.util.Optional.ofNullable(cursor.order()).map(order -> cursor),
                fetch -> joinRequestRepository.findFirstPage(communityId, user.getId(), fetch),
                (cursor, fetch) -> joinRequestRepository.findPageBefore(communityId, user.getId(),
                        cursor.order().toInstant(ZoneOffset.UTC), cursor.publicId(), fetch),
                JoinRequestDto::requestedAt, JoinRequestDto::id);
    }

    // ---- Expelled and log ----

    /** "Expulsadas": only for the staff; everybody else gets the 404 of a missing community. */
    @Transactional(readOnly = true)
    public CursorPageDto<BannedMemberDto> banned(UUID communityPublicId, UserAccount user, String before, int limit) {
        Long communityId = internalId(communityPublicId);
        requireStaff(communityId, user);
        return page(before, limit, OpaqueCursor.BANNED,
                cursor -> logRepository.findByPublicIdAndCommunityId(cursor.publicId(), communityId)
                        .map(l -> new Position(l.getCreatedAt(), l.getId())),
                fetch -> logRepository.findFirstBannedPage(communityId, fetch),
                (position, fetch) -> logRepository.findBannedPageBefore(communityId, position.at(), position.id(), fetch),
                BannedMemberDto::bannedAt, BannedMemberDto::id);
    }

    @Transactional(readOnly = true)
    public CursorPageDto<ModerationLogEntryDto> moderationLog(UUID communityPublicId, UserAccount user, String before, int limit) {
        Long communityId = internalId(communityPublicId);
        requireStaff(communityId, user);
        return page(before, limit, OpaqueCursor.MODERATION_LOG,
                cursor -> logRepository.findByPublicIdAndCommunityId(cursor.publicId(), communityId)
                        .map(l -> new Position(l.getCreatedAt(), l.getId())),
                fetch -> logRepository.findFirstPage(communityId, fetch),
                (position, fetch) -> logRepository.findPageBefore(communityId, position.at(), position.id(), fetch),
                ModerationLogEntryDto::createdAt, ModerationLogEntryDto::id);
    }

    private record Position(Instant at, Long id) {
    }

    /**
     * Keyset page: asks for one more row than the page to know whether there is a next one. {@code positionOf} turns
     * the cursor into a position; an empty one is a 400. The log lists take it from the row the cursor names, which
     * must belong to this community; the requests, whose rows are deleted when decided, from the token (BUG-180).
     */
    static <T, P> CursorPageDto<T> page(String before, int limit, String kind,
                                         Function<OpaqueCursor, java.util.Optional<P>> positionOf,
                                         Function<Limit, List<T>> first,
                                         java.util.function.BiFunction<P, Limit, List<T>> after,
                                      Function<T, Instant> createdAt, Function<T, UUID> publicId) {
        int size = Math.clamp(limit, 1, MAX_PAGE);
        OpaqueCursor cursor = OpaqueCursor.decode(before, kind);
        Limit fetch = Limit.of(size + 1);
        List<T> rows;
        if (cursor == null) {
            rows = first.apply(fetch);
        } else {
            P position = positionOf.apply(cursor).orElseThrow(() -> new BadRequestException(MessageKey.of("error.cursor.invalid")));
            rows = after.apply(position, fetch);
        }
        boolean hasMore = rows.size() > size;
        List<T> items = rows.subList(0, Math.min(size, rows.size()));
        String next = null;
        if (hasMore) {
            T last = items.get(items.size() - 1);
            next = OpaqueCursor.encode(kind, LocalDateTime.ofInstant(createdAt.apply(last), ZoneOffset.UTC), publicId.apply(last));
        }
        return new CursorPageDto<>(items, next);
    }

    // ---- Shared rules ----

    private record Acting(CommunityMember actor, CommunityMember target) {
    }

    /**
     * The acting staff member and the target, both locked in a fixed order (so two moderators acting on each other do
     * not deadlock). Not staff: 404 like a missing community. Target not a member of the community: 404.
     */
    private Acting lockActingPair(Long communityId, UserAccount user, String username) {
        requireStaff(communityId, user);
        UserAccount targetUser = userAccountRepository.findByUsernameIgnoreCase(username)
                .orElseThrow(() -> new NotFoundException(NO_MEMBER));
        boolean actorFirst = user.getId() < targetUser.getId();
        CommunityMember first = memberRepository.lockMember(communityId, actorFirst ? user.getId() : targetUser.getId()).orElse(null);
        CommunityMember second = user.getId().equals(targetUser.getId()) ? first
                : memberRepository.lockMember(communityId, actorFirst ? targetUser.getId() : user.getId()).orElse(null);
        CommunityMember actor = actorFirst ? first : second;
        CommunityMember target = actorFirst ? second : first;
        // Re-checked under the lock: she may have been demoted or expelled a moment ago
        if (actor == null || actor.getStatus() == MemberStatus.BANNED || actor.getRole() == CommunityRole.MEMBER) {
            throw new NotFoundException(NOT_FOUND);
        }
        if (target == null) {
            throw new NotFoundException(NO_MEMBER);
        }
        return new Acting(actor, target);
    }

    /** Hierarchy for mute and ban: nobody on herself or on the owner; a moderator only on plain members. */
    private void authorize(Long communityId, UserAccount user, CommunityMember target, MessageKey ownerMessage) {
        rejectSelfOrOwner(target, user, ownerMessage);
        CommunityMember actor = memberRepository.findByCommunityIdAndUserAccountId(communityId, user.getId())
                .orElseThrow(() -> new NotFoundException(NOT_FOUND));
        if (actor.getRole() != CommunityRole.OWNER && target.getRole() != CommunityRole.MEMBER) {
            throw new ForbiddenException(MessageKey.of("community.moderateModerators.ownerOnly"));
        }
    }

    private static void rejectSelfOrOwner(CommunityMember target, UserAccount user, MessageKey ownerMessage) {
        if (target.getRole() == CommunityRole.OWNER) {
            throw new ConflictException(ownerMessage);
        }
        if (target.getUserAccount().getId().equals(user.getId())) {
            throw new BadRequestException(MessageKey.of("community.moderation.self"));
        }
    }

    private static void requireNotBanned(CommunityMember target) {
        if (target.getStatus() == MemberStatus.BANNED) {
            throw new ConflictException(MessageKey.of("community.member.banned"));
        }
    }

    /** The caller's member row if she is the owner or a moderator and not banned; otherwise the uniform 404. */
    private CommunityMember requireStaff(Long communityId, UserAccount user) {
        return memberRepository.findByCommunityIdAndUserAccountId(communityId, user.getId())
                .filter(m -> m.getStatus() != MemberStatus.BANNED)
                .filter(m -> m.getRole() == CommunityRole.OWNER || m.getRole() == CommunityRole.MODERATOR)
                .orElseThrow(() -> new NotFoundException(NOT_FOUND));
    }

    private void log(Long communityId, Long actorId, Long targetId, ModerationAction action, String reason) {
        logRepository.save(new CommunityModerationLog(communityId, actorId, targetId, action, reason));
    }

    private Long internalId(UUID publicId) {
        return communityRepository.findIdByPublicId(publicId).orElseThrow(() -> new NotFoundException(NOT_FOUND));
    }

    /** A PATCH may name the community by its slug or by its public id. */
    private Long resolve(String ref) {
        try {
            return internalId(UUID.fromString(ref));
        } catch (IllegalArgumentException notAUuid) {
            return communityRepository.findIdBySlug(ref).orElseThrow(() -> new NotFoundException(NOT_FOUND));
        }
    }

    private static String cleanReason(String reason) {
        return reason == null || reason.isBlank() ? null : reason.strip();
    }

    private static String requiredText(JsonNode body, String field, int max) {
        JsonNode node = body.get(field);
        if (node == null || !node.isTextual()) {
            throw new BadRequestException(MessageKey.of("error.field.invalid", field));
        }
        if (node.asText().length() > max) {
            throw new BadRequestException(MessageKey.of("error.field.tooLong", field, String.valueOf(max)));
        }
        return node.asText();
    }

    /** Text or explicit null (clears it); blank also clears it. */
    private static String optionalText(JsonNode body, String field, int max) {
        JsonNode node = body.get(field);
        if (node == null || node.isNull()) {
            return null;
        }
        String text = requiredText(body, field, max);
        return text.isBlank() ? null : text.strip();
    }

    /** D-081: {@code {name, province?, country, latitude, longitude}}; {@link ZoneService#applyPlace} checks the values. */
    private static io.github.yagogefaell.asaltamontes.community.dto.PlaceInputDto place(JsonNode node) {
        if (node == null || !node.isObject() || !node.path("latitude").isNumber() || !node.path("longitude").isNumber()
                || !node.path("name").isTextual() || !node.path("country").isTextual()
                || !(node.path("province").isMissingNode() || node.path("province").isNull() || node.path("province").isTextual())) {
            throw new BadRequestException(MessageKey.of("validation.community.place.required"));
        }
        // Bounded before normalizing, like optionalText: the bean validation of POST does not run here
        if (node.get("name").asText().length() > PLACE_MAX * 2
                || (node.path("province").isTextual() && node.get("province").asText().length() > PLACE_MAX * 2)) {
            throw new BadRequestException(MessageKey.of("validation.place.name.size"));
        }
        return new io.github.yagogefaell.asaltamontes.community.dto.PlaceInputDto(node.get("name").asText(),
                node.path("province").isTextual() ? node.get("province").asText() : null, node.get("country").asText(),
                node.get("latitude").asDouble(), node.get("longitude").asDouble());
    }

    private static io.github.yagogefaell.asaltamontes.event.domain.EventVisibility eventVisibility(JsonNode node) {
        if (node != null && node.isTextual()) {
            String value = node.asText();
            if (value.equals("PUBLIC") || value.equals("COMMUNITY")) {
                return io.github.yagogefaell.asaltamontes.event.domain.EventVisibility.valueOf(value);
            }
        }
        throw new BadRequestException(MessageKey.of("community.eventVisibility.invalid"));
    }

    private static CommunityVisibility visibility(JsonNode node) {
        try {
            return CommunityVisibility.valueOf(node.asText());
        } catch (IllegalArgumentException e) {
            throw new BadRequestException(MessageKey.of("community.visibility.invalid"));
        }
    }
}
