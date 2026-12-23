package io.github.yagogefaell.asaltamontes.community.service;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.yagogefaell.asaltamontes.admin.domain.AdminAction;
import io.github.yagogefaell.asaltamontes.admin.domain.AdminAuditLog;
import io.github.yagogefaell.asaltamontes.admin.repository.AdminAuditLogRepository;
import io.github.yagogefaell.asaltamontes.common.exceptions.BadRequestException;
import io.github.yagogefaell.asaltamontes.common.exceptions.ConflictException;
import io.github.yagogefaell.asaltamontes.common.exceptions.ForbiddenException;
import io.github.yagogefaell.asaltamontes.common.exceptions.NotFoundException;
import io.github.yagogefaell.asaltamontes.common.i18n.MessageKey;
import io.github.yagogefaell.asaltamontes.common.pagination.OpaqueCursor;
import io.github.yagogefaell.asaltamontes.community.domain.Community;
import io.github.yagogefaell.asaltamontes.community.domain.CommunityMember;
import io.github.yagogefaell.asaltamontes.community.domain.CommunityRole;
import io.github.yagogefaell.asaltamontes.community.domain.MemberStatus;
import io.github.yagogefaell.asaltamontes.community.dto.AdminCaptainDto;
import io.github.yagogefaell.asaltamontes.community.dto.AdminCommunityCaptainsDto;
import io.github.yagogefaell.asaltamontes.community.dto.AdminOwnerRuleWarningDto;
import io.github.yagogefaell.asaltamontes.community.dto.CursorPageDto;
import io.github.yagogefaell.asaltamontes.community.dto.ModerationLogEntryDto;
import io.github.yagogefaell.asaltamontes.community.repository.CommunityMemberRepository;
import io.github.yagogefaell.asaltamontes.community.repository.CommunityModerationLogRepository;
import io.github.yagogefaell.asaltamontes.community.repository.CommunityRepository;
import io.github.yagogefaell.asaltamontes.report.domain.ReportTargetType;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccountRole;
import io.github.yagogefaell.asaltamontes.user.repository.UserAccountRepository;
import lombok.RequiredArgsConstructor;

/**
 * T76 (D-061 read with D-077): the administration designates and removes the coordinators of a verified community
 * from the panel. A coordinator is a captain (OWNER or MODERATOR) designated from here; there is no new role and
 * nothing changes in what members see.
 *
 * <p>Rules: only an ADMIN; only on verified communities; every change goes to {@code admin_audit_log} in the same
 * transaction. Designating a member makes her a moderator; removing a captain makes her a plain member (the owner is
 * removed only by giving the ownership to someone else). A transfer from the panel keeps the seal, unlike one made by
 * the owner (T33). Member rows are locked before the community, in the order of the owner's own transfer, so the two
 * cannot deadlock.
 */
@Service
@RequiredArgsConstructor
public class CommunityCoordinatorService {

    private static final MessageKey NOT_FOUND = MessageKey.of("community.notFound");
    private static final MessageKey NO_MEMBER = MessageKey.of("community.member.notFound");
    private static final int MAX_CAPTAINS = 100;
    private static final int DEFAULT_PAGE = 20;
    private static final int MAX_PAGE = 50;

    private final CommunityRepository communityRepository;
    private final CommunityMemberRepository memberRepository;
    private final CommunityModerationLogRepository logRepository;
    private final UserAccountRepository userAccountRepository;
    private final AdminAuditLogRepository auditLog;
    private final CoordinatorProperties properties;

    @Transactional(readOnly = true)
    public AdminCommunityCaptainsDto captains(UserAccount actor, String slug) {
        requireAdmin(actor);
        Long communityId = communityId(slug);
        Community community = communityRepository.findById(communityId).orElseThrow(() -> new NotFoundException(NOT_FOUND));
        List<AdminCaptainDto> captains = memberRepository.findCaptainsForAdmin(communityId, Limit.of(MAX_CAPTAINS)).stream()
                .map(r -> new AdminCaptainDto(r.username(), r.fullName(), r.profilePictureUrl(), r.role(),
                        r.designatedAt() != null,
                        // Only the real one: the username is not reserved, the ✓ (T77) is given by an admin
                        r.verified() && properties.isAssociation(r.username())))
                .toList();
        boolean ruleMet = captains.stream()
                .anyMatch(c -> c.role() == CommunityRole.OWNER && (c.designated() || c.association()));
        return new AdminCommunityCaptainsDto(community.getSlug(), community.getName(), community.getVerifiedAt() != null,
                ruleMet, captains);
    }

    /** A member becomes a moderator; a captain keeps her role. Either way she is now a designated coordinator. */
    @Transactional
    public void designate(UserAccount actor, String slug, String username) {
        requireAdmin(actor);
        Long communityId = communityId(slug);
        UserAccount user = user(username);
        CommunityMember member = memberRepository.lockMember(communityId, user.getId())
                .orElseThrow(() -> new NotFoundException(NO_MEMBER));
        Community community = lockVerified(communityId);
        requireNotBanned(member);
        requireUsable(user);
        if (member.getDesignatedAt() != null) {
            throw new ConflictException(MessageKey.of("community.coordinator.already"));
        }
        CommunityRole before = member.getRole();
        if (before == CommunityRole.MEMBER) {
            member.setRole(CommunityRole.MODERATOR);
        }
        member.setDesignatedAt(Instant.now());
        audit(actor, AdminAction.COORDINATOR_DESIGNATED, community, user, before + " → " + member.getRole());
    }

    /** A moderator (designated or named by the owner) goes back to plain member. The owner: transfer first. */
    @Transactional
    public void remove(UserAccount actor, String slug, String username) {
        requireAdmin(actor);
        Long communityId = communityId(slug);
        UserAccount user = user(username);
        CommunityMember member = memberRepository.lockMember(communityId, user.getId())
                .orElseThrow(() -> new NotFoundException(NO_MEMBER));
        Community community = lockVerified(communityId);
        if (member.getRole() == CommunityRole.OWNER) {
            throw new ConflictException(MessageKey.of("community.coordinator.ownerTransferFirst"));
        }
        if (member.getRole() != CommunityRole.MODERATOR || member.getStatus() == MemberStatus.BANNED) {
            throw new ConflictException(MessageKey.of("community.captain.not"));
        }
        String note = member.getDesignatedAt() != null ? "MODERATOR (designada) → MEMBER" : "MODERATOR → MEMBER";
        member.setRole(CommunityRole.MEMBER);
        member.setDesignatedAt(null);
        audit(actor, AdminAction.COORDINATOR_REMOVED, community, user, note);
    }

    /**
     * D-061.3: the ownership goes to the association's account or to a coordinator; whoever receives it from here is
     * designated by that very act. The previous owner stays as a moderator (her own designation, if any, stays). The
     * seal stays (T75 rule for changes made by the administration).
     */
    @Transactional
    public void transferOwnership(UserAccount actor, String slug, String username) {
        requireAdmin(actor);
        Long communityId = communityId(slug);
        UserAccount user = user(username);
        Long ownerId = memberRepository.findOwnerIds(communityId, Limit.of(1)).stream().findFirst().orElse(null);
        if (user.getId().equals(ownerId)) {
            throw new ConflictException(MessageKey.of("community.owner.already"));
        }
        // Both rows locked in a fixed order (by user id), as the owner's own transfer does
        CommunityMember target;
        CommunityMember owner = null;
        if (ownerId == null) {
            target = memberRepository.lockMember(communityId, user.getId()).orElse(null);
        } else if (user.getId() < ownerId) {
            target = memberRepository.lockMember(communityId, user.getId()).orElse(null);
            owner = memberRepository.lockMember(communityId, ownerId).orElse(null);
        } else {
            owner = memberRepository.lockMember(communityId, ownerId).orElse(null);
            target = memberRepository.lockMember(communityId, user.getId()).orElse(null);
        }
        Community community = lockVerified(communityId);
        if (ownerId != null && (owner == null || owner.getRole() != CommunityRole.OWNER)) {
            throw new ConflictException(MessageKey.of("community.owner.justChanged"));
        }
        if (target == null) {
            throw new NotFoundException(NO_MEMBER);
        }
        requireNotBanned(target);
        requireUsable(user);
        target.setRole(CommunityRole.OWNER);
        target.setStatus(MemberStatus.ACTIVE);
        if (target.getDesignatedAt() == null) {
            target.setDesignatedAt(Instant.now());
        }
        memberRepository.removeMute(communityId, user.getId());
        String previous = "sin propietaria";
        if (owner != null) {
            owner.setRole(CommunityRole.MODERATOR);
            previous = "@" + owner.getUserAccount().getUsername();
        }
        audit(actor, AdminAction.COMMUNITY_OWNER_CHANGED, community, user, previous + " → @" + user.getUsername());
    }

    /** D-061.3: the verified communities that break the owner rule, oldest seal first. */
    @Transactional(readOnly = true)
    public CursorPageDto<AdminOwnerRuleWarningDto> ownerRuleWarnings(UserAccount actor, String before, Integer limit) {
        requireAdmin(actor);
        int size = limit == null ? DEFAULT_PAGE : Math.clamp(limit, 1, MAX_PAGE);
        OpaqueCursor cursor = OpaqueCursor.decode(before, OpaqueCursor.OWNER_RULE);
        if (cursor != null && cursor.order() == null) {
            throw new BadRequestException(MessageKey.of("error.cursor.invalid"));
        }
        Instant at = cursor == null ? Instant.EPOCH : cursor.order().toInstant(ZoneOffset.UTC);
        UUID after = cursor == null ? new UUID(0, 0) : cursor.publicId();
        String association = properties.getAssociationUsername() == null ? ""
                : properties.getAssociationUsername().trim().toLowerCase(Locale.ROOT);
        List<AdminOwnerRuleWarningDto> rows = memberRepository.findOwnerRuleWarnings(association, at, after, Limit.of(size + 1));
        boolean more = rows.size() > size;
        List<AdminOwnerRuleWarningDto> page = more ? rows.subList(0, size) : rows;
        String next = null;
        if (more) {
            AdminOwnerRuleWarningDto last = page.get(page.size() - 1);
            next = OpaqueCursor.encode(OpaqueCursor.OWNER_RULE, LocalDateTime.ofInstant(last.verifiedAt(), ZoneOffset.UTC), last.id());
        }
        return new CursorPageDto<>(page, next);
    }

    /** The changes of role made by the captains themselves (D-061.2: the owner still names moderators), newest first. */
    @Transactional(readOnly = true)
    public CursorPageDto<ModerationLogEntryDto> roleLog(UserAccount actor, String slug, String before, Integer limit) {
        requireAdmin(actor);
        Long communityId = communityId(slug);
        return CommunityModerationService.page(before, limit == null ? DEFAULT_PAGE : limit, OpaqueCursor.MODERATION_LOG,
                cursor -> logRepository.findByPublicIdAndCommunityId(cursor.publicId(), communityId)
                        .map(l -> new Position(l.getCreatedAt(), l.getId())),
                fetch -> logRepository.findFirstRolePage(communityId, fetch),
                (position, fetch) -> logRepository.findRolePageBefore(communityId, position.at(), position.id(), fetch),
                ModerationLogEntryDto::createdAt, ModerationLogEntryDto::id);
    }

    private record Position(Instant at, Long id) {
    }

    // ---- Shared rules ----

    private static void requireAdmin(UserAccount actor) {
        if (actor == null || actor.getRole() != UserAccountRole.ADMIN) {
            throw new ForbiddenException(MessageKey.of("error.forbiddenShort"));
        }
    }

    private Long communityId(String slug) {
        return communityRepository.findIdBySlug(slug).orElseThrow(() -> new NotFoundException(NOT_FOUND));
    }

    private Community lockVerified(Long communityId) {
        Community community = communityRepository.lockById(communityId).orElseThrow(() -> new NotFoundException(NOT_FOUND));
        if (community.getVerifiedAt() == null) {
            throw new ConflictException(MessageKey.of("community.coordinator.verifiedOnly"));
        }
        return community;
    }

    private UserAccount user(String username) {
        return userAccountRepository.findByUsernameIgnoreCase(username == null ? "" : username.strip())
                .orElseThrow(() -> new NotFoundException(NO_MEMBER));
    }

    private static void requireNotBanned(CommunityMember member) {
        if (member.getStatus() == MemberStatus.BANNED) {
            throw new ConflictException(MessageKey.of("community.member.banned"));
        }
    }

    /** A suspended account, or one waiting for deletion, cannot be made a coordinator. */
    private static void requireUsable(UserAccount user) {
        if (user.isSuspended() || user.isDeactivated() || user.isStaff()) {
            throw new ConflictException(MessageKey.of("community.coordinator.notEligible"));
        }
    }

    private void audit(UserAccount actor, AdminAction action, Community community, UserAccount target, String note) {
        AdminAuditLog entry = new AdminAuditLog();
        entry.setActorId(actor.getId());
        entry.setAction(action);
        entry.setTargetType(ReportTargetType.COMMUNITY);
        entry.setTargetPublicId(community.getPublicId());
        entry.setTargetUserId(target.getId());
        entry.setNote(note);
        auditLog.save(entry);
    }
}
