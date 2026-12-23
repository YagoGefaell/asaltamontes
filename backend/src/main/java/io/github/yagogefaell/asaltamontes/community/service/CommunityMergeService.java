package io.github.yagogefaell.asaltamontes.community.service;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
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
import io.github.yagogefaell.asaltamontes.community.domain.Community;
import io.github.yagogefaell.asaltamontes.community.domain.CommunityVisibility;
import io.github.yagogefaell.asaltamontes.community.dto.CommunityMergePreviewDto;
import io.github.yagogefaell.asaltamontes.community.repository.CommunityRepository;
import io.github.yagogefaell.asaltamontes.event.service.EventService;
import io.github.yagogefaell.asaltamontes.recommendation.CommunityActivityStatsJob;
import io.github.yagogefaell.asaltamontes.report.domain.ReportTargetType;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccountRole;
import lombok.RequiredArgsConstructor;

/**
 * T66 (D-052.16): merges a duplicated community into another one from the panel, in one transaction. ADMIN only.
 *
 * <ul>
 *   <li>Members move without duplicates. In both: the higher role stays, but the kept community keeps its only owner
 *       (the owner of the absorbed one comes in as a moderator). The expulsions of the kept one prevail: whoever it
 *       expelled does not come in. Silences, expulsions of the absorbed one and pending requests move too; into a public
 *       community the requests are accepted instead (BUG-182).</li>
 *   <li>Events (past and future), posts and the moderation log move. Events whose visibility differs from the kept
 *       community's setting keep theirs, marked as chosen (D-076), so nothing becomes more open or more closed.</li>
 *   <li>The absorbed community stays as an empty row with {@code merged_into_id}: its slug redirects, and it leaves
 *       lists, searches and every action. Counters and activity are recalculated; the admin audit log records it.</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class CommunityMergeService {

    private static final MessageKey NOT_FOUND = MessageKey.of("community.notFound");

    private final CommunityRepository communityRepository;
    private final CommunityModerationService moderation;
    private final EventService eventService;
    private final CommunityActivityStatsJob activityStats;
    private final AdminAuditLogRepository adminAuditLog;
    private final NamedParameterJdbcTemplate jdbc;
    private final ApplicationEventPublisher eventPublisher;

    private record Pair(Community keep, Community from) {}

    /** What the merge would move, in numbers; changes nothing. */
    @Transactional(readOnly = true)
    public CommunityMergePreviewDto preview(UserAccount actor, String keepSlug, String fromSlug) {
        requireAdmin(actor);
        Long keepId = idOf(keepSlug);
        Long fromId = idOf(fromSlug);
        requireDistinct(keepId, fromId);
        Community keep = communityRepository.findById(keepId).orElseThrow(() -> new NotFoundException(NOT_FOUND));
        Community from = communityRepository.findById(fromId).orElseThrow(() -> new NotFoundException(NOT_FOUND));
        requireNoExposure(keep, from);
        return preview(keep, from);
    }

    @Transactional
    public void merge(UserAccount actor, String keepSlug, String fromSlug, String newName) {
        requireAdmin(actor);
        Pair pair = lockPair(idOf(keepSlug), idOf(fromSlug));
        Community keep = pair.keep();
        Community from = pair.from();
        requireNoExposure(keep, from);
        CommunityMergePreviewDto moved = preview(keep, from);
        MapSqlParameterSource ids = new MapSqlParameterSource().addValue("keep", keep.getId()).addValue("from", from.getId());

        // Who is told, and who stays out of its events: decided before the rows move
        List<Long> told = jdbc.queryForList("""
                SELECT f.user_account_id FROM community_members f
                WHERE f.community_id = :from AND f.status <> 'BANNED'
                  AND NOT EXISTS (SELECT 1 FROM community_members k WHERE k.community_id = :keep
                                  AND k.user_account_id = f.user_account_id AND k.status = 'BANNED')
                """, ids, Long.class);
        // BUG-216: also the ones expelled from the absorbed one with no row in the kept one, who arrive expelled; not the
        // ones expelled there who are members of the kept one, who stay
        List<Long> excluded = jdbc.queryForList("""
                SELECT f.user_account_id FROM community_members f
                JOIN community_members k ON k.community_id = :keep AND k.user_account_id = f.user_account_id AND k.status = 'BANNED'
                WHERE f.community_id = :from AND f.status <> 'BANNED'
                UNION
                SELECT f.user_account_id FROM community_members f
                WHERE f.community_id = :from AND f.status = 'BANNED'
                  AND NOT EXISTS (SELECT 1 FROM community_members k WHERE k.community_id = :keep
                                  AND k.user_account_id = f.user_account_id)
                """, ids, Long.class);

        String fromName = from.getName();
        String wanted = newName == null || newName.isBlank() ? null : SlugGenerator.normalizeName(newName.strip());
        if (wanted != null && wanted.equalsIgnoreCase(fromName)) {
            // The kept community takes the name of the absorbed one (Vigo): free it first, the name is unique
            from.setName("Fusionada " + from.getPublicId());
        }
        from.setMergedIntoId(keep.getId());
        communityRepository.saveAndFlush(from);
        if (wanted != null) {
            // Same rules and audit as a rename from the panel: the seal stays (D-060.6, D-077.3)
            moderation.renameByAdmin(actor, keep.getSlug(), wanted);
            communityRepository.flush();
        }

        moveMembers(ids);
        jdbc.update("""
                DELETE FROM community_join_requests r
                WHERE r.community_id = :from
                  AND (EXISTS (SELECT 1 FROM community_members k WHERE k.community_id = :keep AND k.user_account_id = r.user_id)
                       OR EXISTS (SELECT 1 FROM community_join_requests o WHERE o.community_id = :keep AND o.user_id = r.user_id))
                """, ids);
        jdbc.update("UPDATE community_join_requests SET community_id = :keep WHERE community_id = :from", ids);
        if (keep.getVisibility() == CommunityVisibility.PUBLIC) {
            // BUG-182: a public community has no requests to decide; they are accepted, as when it goes public (BUG-181).
            // In the name of its owner: the panel is not shown (only if there is none, the administration's)
            Long ownerId = jdbc.queryForList("""
                    SELECT user_account_id FROM community_members
                    WHERE community_id = :keep AND role = 'OWNER' AND status <> 'BANNED'
                    """, ids, Long.class).stream().findFirst().orElse(actor.getId());
            moderation.acceptAllRequests(keep.getId(), ownerId);
        }
        jdbc.update("UPDATE community_moderation_log SET community_id = :keep WHERE community_id = :from", ids);
        // T80a: its series go with its events (first: the order the daily job locks them in); one following the setting of
        // the absorbed community keeps its visibility, as its events do below
        jdbc.update("""
                UPDATE event_series SET community_id = :keep,
                                        template = jsonb_set(template, '{visibilityCustom}', to_jsonb(COALESCE(
                                            (template ->> 'visibilityCustom')::boolean
                                            OR template ->> 'visibility' <> :visibility, false)))
                WHERE community_id = :from
                """, new MapSqlParameterSource(ids.getValues()).addValue("visibility", keep.getEventVisibility().name()));
        jdbc.update("""
                UPDATE events SET community_id = :keep,
                                  visibility_custom = visibility_custom OR visibility <> :visibility
                WHERE community_id = :from
                """, new MapSqlParameterSource(ids.getValues()).addValue("visibility", keep.getEventVisibility().name()));
        jdbc.update("UPDATE posts SET community_id = :keep WHERE community_id = :from", ids);
        // A seal asked for the absorbed community no longer means anything
        jdbc.update("""
                UPDATE community_verification_requests
                SET status = 'CANCELLED', resolved_at = now(), resolved_by_id = :actor
                WHERE community_id = :from AND status = 'PENDING'
                """, new MapSqlParameterSource(ids.getValues()).addValue("actor", actor.getId()));
        // One hop: what had been merged into the absorbed one now redirects to the kept one
        jdbc.update("UPDATE communities SET merged_into_id = :keep WHERE merged_into_id = :from", ids);

        // Expelled from the kept community (now or by the merge): out of the events she finds there, as on an expulsion (BUG-074)
        for (Long userId : excluded) {
            eventService.withdrawFromCommunityEvents(keep.getId(), userId, true);
        }

        communityRepository.recalculateMemberCountByIds(List.of(keep.getId(), from.getId()));
        jdbc.update("DELETE FROM community_activity_stats WHERE community_id = :from", ids);
        activityStats.refreshCommunity(keep.getId(), Instant.now());

        AdminAuditLog entry = new AdminAuditLog();
        entry.setActorId(actor.getId());
        entry.setAction(AdminAction.COMMUNITY_MERGED);
        entry.setTargetType(ReportTargetType.COMMUNITY);
        entry.setTargetPublicId(keep.getPublicId());
        entry.setNote(auditNote(fromName, from, keep.getName(), moved));
        adminAuditLog.save(entry);

        eventPublisher.publishEvent(new CommunitiesMerged(keep.getSlug(), keep.getName(), fromName, told));
    }

    /**
     * In both: the higher role, the kept owner the only owner, its expulsions prevailing. Only in the absorbed one: the
     * row moves as it is (an expulsion there stays one), its owner as a moderator; a
     * designation as coordinator (T76) was for the absorbed one and stays behind. Silences move, except onto the owner.
     */
    private void moveMembers(MapSqlParameterSource ids) {
        jdbc.update("""
                UPDATE community_members k
                SET role = CASE WHEN k.role = 'OWNER' THEN 'OWNER'
                                WHEN k.role = 'MODERATOR' OR f.role IN ('OWNER', 'MODERATOR') THEN 'MODERATOR'
                                ELSE 'MEMBER' END
                FROM community_members f
                WHERE k.community_id = :keep AND f.community_id = :from AND f.user_account_id = k.user_account_id
                  AND k.status <> 'BANNED' AND f.status <> 'BANNED'
                """, ids);
        jdbc.update("""
                UPDATE community_members f
                SET community_id = :keep, role = CASE WHEN f.role = 'OWNER' THEN 'MODERATOR' ELSE f.role END,
                    designated_at = NULL
                WHERE f.community_id = :from
                  AND NOT EXISTS (SELECT 1 FROM community_members k WHERE k.community_id = :keep AND k.user_account_id = f.user_account_id)
                """, ids);
        jdbc.update("DELETE FROM community_members WHERE community_id = :from", ids);
        jdbc.update("""
                INSERT INTO community_mutes (community_id, user_id, created_at)
                SELECT :keep, m.user_id, m.created_at FROM community_mutes m
                WHERE m.community_id = :from
                  AND NOT EXISTS (SELECT 1 FROM community_members o WHERE o.community_id = :keep
                                  AND o.user_account_id = m.user_id AND o.role = 'OWNER')
                ON CONFLICT DO NOTHING
                """, ids);
        jdbc.update("DELETE FROM community_mutes WHERE community_id = :from", ids);
        // A silence she had in either applies now, as when a silenced member joins again (T20c)
        jdbc.update("""
                UPDATE community_members k SET status = 'MUTED'
                WHERE k.community_id = :keep AND k.status = 'ACTIVE' AND k.role <> 'OWNER'
                  AND EXISTS (SELECT 1 FROM community_mutes m WHERE m.community_id = :keep AND m.user_id = k.user_account_id)
                """, ids);
    }

    private CommunityMergePreviewDto preview(Community keep, Community from) {
        MapSqlParameterSource ids = new MapSqlParameterSource().addValue("keep", keep.getId()).addValue("from", from.getId());
        Map<String, Object> row = jdbc.queryForMap("""
                SELECT
                  (SELECT count(*) FROM community_members f WHERE f.community_id = :from AND f.status <> 'BANNED'
                     AND NOT EXISTS (SELECT 1 FROM community_members k WHERE k.community_id = :keep
                                     AND k.user_account_id = f.user_account_id)) AS joining,
                  (SELECT count(*) FROM community_members f
                     JOIN community_members k ON k.community_id = :keep AND k.user_account_id = f.user_account_id
                     WHERE f.community_id = :from AND f.status <> 'BANNED' AND k.status <> 'BANNED') AS in_both,
                  (SELECT count(*) FROM community_members f
                     JOIN community_members k ON k.community_id = :keep AND k.user_account_id = f.user_account_id
                     WHERE f.community_id = :from AND f.status <> 'BANNED' AND k.status = 'BANNED') AS excluded,
                  (SELECT count(*) FROM community_members f
                     JOIN community_members k ON k.community_id = :keep AND k.user_account_id = f.user_account_id
                     WHERE f.community_id = :from AND f.status = 'BANNED' AND k.status <> 'BANNED') AS banned_only_there,
                  (SELECT count(*) FROM community_members k WHERE k.community_id = :keep AND k.status <> 'BANNED') AS keep_members,
                  (SELECT count(*) FROM community_members f WHERE f.community_id = :from AND f.status <> 'BANNED') AS from_members,
                  (SELECT count(*) FROM events e WHERE e.community_id = :from) AS events,
                  (SELECT count(*) FROM events e WHERE e.community_id = :from AND e.status = 'SCHEDULED'
                     AND e.starts_at > now()) AS upcoming,
                  (SELECT count(*) FROM posts p WHERE p.community_id = :from AND p.deleted_at IS NULL) AS posts,
                  (SELECT count(*) FROM community_join_requests r WHERE r.community_id = :from
                     AND NOT EXISTS (SELECT 1 FROM community_members k WHERE k.community_id = :keep AND k.user_account_id = r.user_id)
                     AND NOT EXISTS (SELECT 1 FROM community_join_requests o WHERE o.community_id = :keep
                                     AND o.user_id = r.user_id)) AS requests
                """, ids);
        long keepMembers = number(row, "keep_members");
        long joining = number(row, "joining");
        long requests = number(row, "requests");
        // BUG-182: a public community accepts them
        long accepted = keep.getVisibility() == CommunityVisibility.PUBLIC ? requests : 0;
        return new CommunityMergePreviewDto(
                side(keep, keepMembers), side(from, number(row, "from_members")),
                joining, number(row, "in_both"), number(row, "excluded"), number(row, "banned_only_there"),
                number(row, "events"), number(row, "upcoming"), number(row, "posts"), requests,
                keepMembers + joining + accepted);
    }

    private static CommunityMergePreviewDto.Side side(Community community, long members) {
        return new CommunityMergePreviewDto.Side(community.getSlug(), community.getName(), members, community.getVerifiedAt() != null);
    }

    private static long number(Map<String, Object> row, String column) {
        return ((Number) row.get(column)).longValue();
    }

    /** Names, the absorbed one's public id (its row stays) and the numbers; no member is named. */
    private static String auditNote(String fromName, Community from, String keepName, CommunityMergePreviewDto moved) {
        String note = "«" + fromName + "» (" + from.getSlug() + ", " + from.getPublicId() + ") → «" + keepName + "»: "
                + moved.membersJoining() + " miembros nuevos, " + moved.membersInBoth() + " en las dos, "
                + moved.membersExcluded() + " expulsadas que no entran, " + moved.membersBannedOnlyInFrom()
                + " expulsadas de la absorbida que siguen, " + moved.events() + " quedadas, "
                + moved.posts() + " publicaciones, " + moved.joinRequests() + " solicitudes";
        return note.length() > 1000 ? note.substring(0, 1000) : note;
    }

    /** Both rows locked in id order, so two merges (or a merge and an edit) over the same pair cannot deadlock. */
    private Pair lockPair(Long keepId, Long fromId) {
        requireDistinct(keepId, fromId);
        Long first = Math.min(keepId, fromId);
        Long second = Math.max(keepId, fromId);
        Community a = communityRepository.lockById(first).orElseThrow(() -> new NotFoundException(NOT_FOUND));
        Community b = communityRepository.lockById(second).orElseThrow(() -> new NotFoundException(NOT_FOUND));
        Community keep = a.getId().equals(keepId) ? a : b;
        Community from = keep == a ? b : a;
        // Merged or deleted (BUG-152) by someone else while waiting for the lock: it is gone
        if (keep.getMergedIntoId() != null || from.getMergedIntoId() != null || keep.getDeletedAt() != null || from.getDeletedAt() != null) {
            throw new NotFoundException(NOT_FOUND);
        }
        return new Pair(keep, from);
    }

    /**
     * The posts of a community are as visible as the community itself: merging a private one into a public one would
     * show its posts (photos included, also in Explorar) to everyone. Its owner makes it public first, or it is not merged.
     */
    private static void requireNoExposure(Community keep, Community from) {
        if (from.getVisibility() == CommunityVisibility.PRIVATE && keep.getVisibility() != CommunityVisibility.PRIVATE) {
            throw new ConflictException(MessageKey.of("community.merge.privateIntoPublic"));
        }
    }

    private Long idOf(String slug) {
        return communityRepository.findIdBySlug(slug == null ? "" : slug.strip()).orElseThrow(() -> new NotFoundException(NOT_FOUND));
    }

    private static void requireDistinct(Long keepId, Long fromId) {
        if (keepId.equals(fromId)) {
            throw new BadRequestException(MessageKey.of("community.merge.sameCommunity"));
        }
    }

    private static void requireAdmin(UserAccount actor) {
        if (actor == null || actor.getRole() != UserAccountRole.ADMIN) {
            throw new ForbiddenException(MessageKey.of("error.forbiddenShort"));
        }
    }
}
