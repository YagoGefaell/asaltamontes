package io.github.yagogefaell.asaltamontes.community.repository;

import org.springframework.data.domain.Page;
import io.github.yagogefaell.asaltamontes.user.repository.ActiveAccount;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

import io.github.yagogefaell.asaltamontes.community.domain.Community;
import io.github.yagogefaell.asaltamontes.community.dto.CommunityCaptainDto;
import io.github.yagogefaell.asaltamontes.community.dto.CommunityDetailsDto;
import io.github.yagogefaell.asaltamontes.community.dto.CommunityMemberDto;
import io.github.yagogefaell.asaltamontes.community.dto.CommunitySearchDto;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CommunityRepository extends JpaRepository<Community, Long> {

    // The API only knows public ids (D-021); served by the unique index on public_id
    Optional<Community> findByPublicId(UUID publicId);

    // T66: a merged community is gone for every action; only its slug still answers, with a redirect
    @Query("SELECT c.id FROM Community c WHERE c.publicId = :publicId AND c.mergedIntoId IS NULL AND c.deletedAt IS NULL")
    Optional<Long> findIdByPublicId(@Param("publicId") UUID publicId);

    @Query("SELECT COUNT(c) > 0 FROM Community c WHERE c.id = :id AND c.visibility = io.github.yagogefaell.asaltamontes.community.domain.CommunityVisibility.PUBLIC")
    boolean isPublic(@Param("id") Long id);

    @Query("SELECT c.id FROM Community c WHERE c.slug = :slug AND c.mergedIntoId IS NULL AND c.deletedAt IS NULL")
    Optional<Long> findIdBySlug(@Param("slug") String slug);

    /** T66: the slug of the community a merged one went into, for the redirect of its old links. */
    @Query("SELECT k.slug FROM Community c JOIN Community k ON k.id = c.mergedIntoId WHERE c.slug = :slug")
    Optional<String> findMergedIntoSlug(@Param("slug") String slug);

    /**
     * Shared lock to create an event in it (T94): a change of who sees its events (under lockById) cannot slip between
     * reading the setting and inserting the event, which would leave a public event in a members-only community.
     */
    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("SELECT c FROM Community c WHERE c.publicId = :publicId AND c.mergedIntoId IS NULL AND c.deletedAt IS NULL")
    Optional<Community> findForShareByPublicId(@Param("publicId") java.util.UUID publicId);

    /**
     * BUG-161: shared lock to insert something tied to the community by its slug (a post on its Wall). A merge or a
     * delete in progress holds the row; once it commits the community is not found, so nothing lands in the empty one.
     */
    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("SELECT c FROM Community c WHERE c.slug = :slug AND c.mergedIntoId IS NULL AND c.deletedAt IS NULL")
    Optional<Community> findForShareBySlug(@Param("slug") String slug);

    /**
     * BUG-152: the community is deleted but its row stays, hidden everywhere (like a merged one). What a hard delete
     * removed by cascade goes (posts and their likes and comments, requests, mutes, stats, verification requests) and
     * so does its seal. Its events and its bans stay. With {@code freeName} (its owner deleted it) the name and the slug
     * are freed, replaced by values no community can be created or renamed to: names lose their format characters
     * (U+2060 here) when normalized and slugs never have '_', so nobody can take them first and block the delete. A
     * community removed by the moderation keeps them, so nobody takes its old links at once.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = """
        WITH posts_gone AS (DELETE FROM posts WHERE community_id = :id),
             requests_gone AS (DELETE FROM community_join_requests WHERE community_id = :id),
             mutes_gone AS (DELETE FROM community_mutes WHERE community_id = :id),
             stats_gone AS (DELETE FROM community_activity_stats WHERE community_id = :id),
             verification_gone AS (DELETE FROM community_verification_requests WHERE community_id = :id)
        UPDATE communities SET deleted_at = now(), member_count = 0, verified_at = NULL,
                               name = CASE WHEN :freeName THEN chr(8288) || 'Comunidad borrada ' || public_id ELSE name END,
                               slug = CASE WHEN :freeName THEN '_borrada_' || replace(public_id::text, '-', '') ELSE slug END
        WHERE id = :id
        """, nativeQuery = true)
    int markDeleted(@Param("id") Long id, @Param("freeName") boolean freeName);

    /** Row lock for the actions that change the community itself (edit, transfer), so two cannot interleave. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM Community c WHERE c.id = :id")
    Optional<Community> lockById(@Param("id") Long id);

    @Query("""
        SELECT new io.github.yagogefaell.asaltamontes.community.dto.CommunityMemberDto(
            u.username,
            u.profile.fullName,
            u.profile.profilePictureUrl,
            cm.role,
            cm.status,
            (CASE WHEN f.id IS NOT NULL THEN true ELSE false END)
        )
        FROM CommunityMember cm
        JOIN cm.userAccount u
        LEFT JOIN UserFollow f ON f.following = u AND f.follower.id = :currentUserId
        WHERE cm.community.id = :communityId
          AND u.id <> :currentUserId
          AND """ + ActiveAccount.U + """
          AND cm.status <> io.github.yagogefaell.asaltamontes.community.domain.MemberStatus.BANNED
          AND NOT EXISTS (
              SELECT 1 FROM UserBlock bl
              WHERE (bl.blocker.id = :currentUserId AND bl.blocked.id = u.id)
                 OR (bl.blocked.id = :currentUserId AND bl.blocker.id = u.id)
          )
    """)
    Page<CommunityMemberDto> findMembersExcept(@Param("communityId") Long communityId, @Param("currentUserId") Long currentUserId, Pageable pageable);

    /** T65a: owner first, then the moderators by username; active accounts not blocked either way with the viewer (D-022). */
    @Query("""
        SELECT new io.github.yagogefaell.asaltamontes.community.dto.CommunityCaptainDto(
            u.username, u.profile.fullName, u.profile.profilePictureUrl, cm.role)
        FROM CommunityMember cm
        JOIN cm.userAccount u
        WHERE cm.community.id = :communityId
          AND cm.role IN (io.github.yagogefaell.asaltamontes.community.domain.CommunityRole.OWNER,
                          io.github.yagogefaell.asaltamontes.community.domain.CommunityRole.MODERATOR)
          AND cm.status <> io.github.yagogefaell.asaltamontes.community.domain.MemberStatus.BANNED
          AND """ + ActiveAccount.U + """
          AND NOT EXISTS (
              SELECT 1 FROM UserBlock bl
              WHERE (bl.blocker.id = :viewerId AND bl.blocked.id = u.id)
                 OR (bl.blocked.id = :viewerId AND bl.blocker.id = u.id)
          )
        ORDER BY CASE WHEN cm.role = io.github.yagogefaell.asaltamontes.community.domain.CommunityRole.OWNER THEN 0 ELSE 1 END,
                 u.username
    """)
    List<CommunityCaptainDto> findCaptains(@Param("communityId") Long communityId, @Param("viewerId") Long viewerId, Pageable pageable);

    /** T65a: published events (drafts and cancelled ones do not count) that started in [from, to], members-only ones only for a member; idx_events_community_starts_at. */
    @Query(value = """
        SELECT count(*) FROM events
        WHERE community_id = :communityId AND status = 'SCHEDULED' AND starts_at >= :from AND starts_at <= :to
          AND (:member OR visibility = 'PUBLIC')
    """, nativeQuery = true)
    long countEventsStartedBetween(@Param("communityId") Long communityId, @Param("member") boolean member,
                                   @Param("from") java.time.Instant from,
                                   @Param("to") java.time.Instant to);

    // pattern: lowercase, with LIKE wildcards escaped and wrapped in % (CommunityService); city and province:
    // lowercase, or "" for "any" (never null: a null parameter has no type for PostgreSQL)
    @Query("""
        SELECT new io.github.yagogefaell.asaltamontes.community.dto.CommunitySearchDto(
            c.publicId,
            c.name,
            c.slug,
            c.imageUrl,
            m.role,
            c.memberCount,
            c.visibility,
            c.city,
            c.province,
            (CASE WHEN c.verifiedAt IS NOT NULL THEN true ELSE false END),
            (CASE WHEN EXISTS (SELECT 1 FROM CommunityJoinRequest r WHERE r.communityId = c.id AND r.userId = :user)
                  THEN true ELSE false END)
        )
        FROM Community c
        LEFT JOIN CommunityMember m ON m.community = c AND m.userAccount.id = :user AND m.status <> io.github.yagogefaell.asaltamontes.community.domain.MemberStatus.BANNED
        WHERE LOWER(c.name) LIKE :pattern ESCAPE '\\'
          AND c.mergedIntoId IS NULL AND c.deletedAt IS NULL
          AND (:city = '' OR LOWER(c.city) = :city)
          AND (:province = '' OR LOWER(c.province) = :province)
    """)
    Page<CommunitySearchDto> searchCommunities(@Param("user") Long user, @Param("pattern") String pattern,
                                               @Param("city") String city, @Param("province") String province, Pageable pageable);

    /**
     * D-081: the communities near a town, offered while creating one: those in its zone ({@code zoneId}, -1 without
     * zone) and those whose place is within {@code km} (a box first, then the haversine of the events near her). The
     * verified ones first, then the nearest (same zone without place, last). Same visibility as the search (private
     * ones are listed; their content is not), minus the ones she is banned from.
     */
    @Query("""
        SELECT new io.github.yagogefaell.asaltamontes.community.dto.CommunitySearchDto(
            c.publicId,
            c.name,
            c.slug,
            c.imageUrl,
            m.role,
            c.memberCount,
            c.visibility,
            c.city,
            c.province,
            (CASE WHEN c.verifiedAt IS NOT NULL THEN true ELSE false END),
            (CASE WHEN EXISTS (SELECT 1 FROM CommunityJoinRequest r WHERE r.communityId = c.id AND r.userId = :user)
                  THEN true ELSE false END)
        )
        FROM Community c
        LEFT JOIN CommunityMember m ON m.community = c AND m.userAccount.id = :user AND m.status <> io.github.yagogefaell.asaltamontes.community.domain.MemberStatus.BANNED
        WHERE (c.zoneId = :zoneId
               OR (c.latitude BETWEEN :minLat AND :maxLat AND c.longitude BETWEEN :minLng AND :maxLng
                   AND 2 * 6371.0 * asin(least(1.0, sqrt(power(sin(radians(c.latitude - :lat) / 2), 2)
                       + cos(radians(:lat)) * cos(radians(c.latitude)) * power(sin(radians(c.longitude - :lng) / 2), 2)))) <= :km))
          AND c.mergedIntoId IS NULL AND c.deletedAt IS NULL
          AND NOT EXISTS (SELECT 1 FROM CommunityMember b WHERE b.community = c AND b.userAccount.id = :user
                          AND b.status = io.github.yagogefaell.asaltamontes.community.domain.MemberStatus.BANNED)
        ORDER BY (CASE WHEN c.verifiedAt IS NOT NULL THEN 0 ELSE 1 END),
                 (CASE WHEN c.latitude IS NULL THEN 1 ELSE 0 END),
                 (power(c.latitude - :lat, 2) + power((c.longitude - :lng) * cos(radians(:lat)), 2)),
                 c.memberCount DESC, c.publicId ASC
    """)
    List<CommunitySearchDto> findNear(@Param("zoneId") Long zoneId, @Param("lat") double lat, @Param("lng") double lng,
                                      @Param("km") double km, @Param("minLat") double minLat, @Param("maxLat") double maxLat,
                                      @Param("minLng") double minLng, @Param("maxLng") double maxLng,
                                      @Param("user") Long user, org.springframework.data.domain.Limit limit);

    boolean existsByNameIgnoreCase(String name);

    boolean existsBySlug(String slug);

    @Query("""
        SELECT new io.github.yagogefaell.asaltamontes.community.dto.CommunityDetailsDto(
            c.publicId,
            c.name,
            c.slug,
            c.description,
            c.imageUrl,
            m.role,
            c.memberCount,
            c.visibility,
            c.city,
            c.province,
            (CASE WHEN EXISTS (SELECT 1 FROM CommunityJoinRequest r WHERE r.communityId = c.id AND r.userId = :userId)
                  THEN true ELSE false END),
            (CASE WHEN c.verifiedAt IS NOT NULL THEN true ELSE false END),
            c.eventVisibility,
            c.membersOpenEvents,
            (CASE WHEN m.id IS NOT NULL AND EXISTS (SELECT 1 FROM ConversationParticipant p
                      WHERE p.user.id = :userId AND p.conversation.lastMessageAt IS NOT NULL
                        AND p.conversation.managedBy = io.github.yagogefaell.asaltamontes.message.domain.ManagedBy.COMMUNITY
                        AND p.conversation.managedRefId = c.id)
                  THEN true ELSE false END),
            z.slug, z.name, z.country, c.country, c.latitude, c.longitude
        )
        FROM Community c
        LEFT JOIN CommunityMember m ON m.community = c AND m.userAccount.id = :userId AND m.status <> io.github.yagogefaell.asaltamontes.community.domain.MemberStatus.BANNED
        LEFT JOIN Zone z ON z.id = c.zoneId
        WHERE c.slug = :slug AND c.mergedIntoId IS NULL AND c.deletedAt IS NULL
    """)
    Optional<CommunityDetailsDto> findCommunityBySlug(@Param("slug") String slug, @Param("userId") Long userId);

    // Links shared before T14 use the name
    @Query("""
        SELECT new io.github.yagogefaell.asaltamontes.community.dto.CommunityDetailsDto(
            c.publicId,
            c.name,
            c.slug,
            c.description,
            c.imageUrl,
            m.role,
            c.memberCount,
            c.visibility,
            c.city,
            c.province,
            (CASE WHEN EXISTS (SELECT 1 FROM CommunityJoinRequest r WHERE r.communityId = c.id AND r.userId = :userId)
                  THEN true ELSE false END),
            (CASE WHEN c.verifiedAt IS NOT NULL THEN true ELSE false END),
            c.eventVisibility,
            c.membersOpenEvents,
            (CASE WHEN m.id IS NOT NULL AND EXISTS (SELECT 1 FROM ConversationParticipant p
                      WHERE p.user.id = :userId AND p.conversation.lastMessageAt IS NOT NULL
                        AND p.conversation.managedBy = io.github.yagogefaell.asaltamontes.message.domain.ManagedBy.COMMUNITY
                        AND p.conversation.managedRefId = c.id)
                  THEN true ELSE false END),
            z.slug, z.name, z.country, c.country, c.latitude, c.longitude
        )
        FROM Community c
        LEFT JOIN CommunityMember m ON m.community = c AND m.userAccount.id = :userId AND m.status <> io.github.yagogefaell.asaltamontes.community.domain.MemberStatus.BANNED
        LEFT JOIN Zone z ON z.id = c.zoneId
        WHERE LOWER(c.name) = LOWER(:name) AND c.mergedIntoId IS NULL AND c.deletedAt IS NULL
    """)
    Optional<CommunityDetailsDto> findCommunityByName(@Param("name") String name, @Param("userId") Long userId);

    @Modifying
    @Query("UPDATE Community c SET c.memberCount = c.memberCount + 1 WHERE c.id = :id")
    void incrementMemberCount(@Param("id") Long id);

    @Modifying
    @Query("UPDATE Community c SET c.memberCount = GREATEST(c.memberCount - 1, 0) WHERE c.id = :id")
    void decrementMemberCount(@Param("id") Long id);

    @Query("SELECT c.id FROM Community c")
    Slice<Long> findAllIds(Pageable pageable);

    @Modifying
    @Query("""
        UPDATE Community c
        SET c.memberCount = (
            SELECT COUNT(m) FROM CommunityMember m
            WHERE m.community = c
              AND m.status <> io.github.yagogefaell.asaltamontes.community.domain.MemberStatus.BANNED
        )
        WHERE c.id IN :ids
    """)
    void recalculateMemberCountByIds(@Param("ids") List<Long> ids);
}
