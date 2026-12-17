package io.github.yagogefaell.asaltamontes.community.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.Lock;

import jakarta.persistence.LockModeType;

import io.github.yagogefaell.asaltamontes.community.domain.CommunityMember;
import io.github.yagogefaell.asaltamontes.community.domain.MemberStatus;
import io.github.yagogefaell.asaltamontes.community.dto.CommunitySearchDto;

public interface CommunityMemberRepository extends JpaRepository<CommunityMember, Long> {
    /**
     * Her communities (T31c), in one statement. The caller sorts (the day she joined by default). Their chats are
     * archived (T65c), so the row no longer carries one.
     */
    @Query(value = """
        SELECT new io.github.yagogefaell.asaltamontes.community.repository.CommunityMemberRepository$MyCommunityRow(
            c.id, c.publicId, c.name, c.slug, c.imageUrl, m.role, c.memberCount, c.visibility, c.city, c.province,
            (CASE WHEN c.verifiedAt IS NOT NULL THEN true ELSE false END), c.eventVisibility, c.membersOpenEvents)
        FROM CommunityMember m
        JOIN m.community c
        WHERE m.userAccount.id = :userId
          AND m.status <> io.github.yagogefaell.asaltamontes.community.domain.MemberStatus.BANNED
          AND c.deletedAt IS NULL
    """, countQuery = """
        SELECT COUNT(m) FROM CommunityMember m
        WHERE m.userAccount.id = :userId
          AND m.status <> io.github.yagogefaell.asaltamontes.community.domain.MemberStatus.BANNED
          AND m.community.deletedAt IS NULL
    """)
    Page<MyCommunityRow> findMyCommunities(@Param("userId") Long userId, Pageable pageable);

    record MyCommunityRow(Long communityInternalId, java.util.UUID id, String name, String slug, String imageUrl,
                          io.github.yagogefaell.asaltamontes.community.domain.CommunityRole role, Long memberCount,
                          io.github.yagogefaell.asaltamontes.community.domain.CommunityVisibility visibility,
                          String city, String province, boolean verified, io.github.yagogefaell.asaltamontes.event.domain.EventVisibility eventVisibility,
                          boolean membersOpenEvents) {
    }

    /** PUBLIC communities of {@code targetId} (T31b); {@code role} is the viewer's, null if she is not a member. */
    @Query(value = """
        SELECT new io.github.yagogefaell.asaltamontes.community.dto.CommunitySearchDto(
            c.publicId,
            c.name,
            c.slug,
            c.imageUrl,
            vm.role,
            c.memberCount,
            c.visibility,
            c.city,
            c.province,
            (CASE WHEN c.verifiedAt IS NOT NULL THEN true ELSE false END)
        )
        FROM CommunityMember tm
        JOIN tm.community c
        LEFT JOIN CommunityMember vm ON vm.community = c AND vm.userAccount.id = :viewerId
             AND vm.status <> io.github.yagogefaell.asaltamontes.community.domain.MemberStatus.BANNED
        WHERE tm.userAccount.id = :targetId
          AND tm.status <> io.github.yagogefaell.asaltamontes.community.domain.MemberStatus.BANNED
          AND c.visibility = io.github.yagogefaell.asaltamontes.community.domain.CommunityVisibility.PUBLIC
    """, countQuery = """
        SELECT COUNT(tm) FROM CommunityMember tm
        WHERE tm.userAccount.id = :targetId
          AND tm.status <> io.github.yagogefaell.asaltamontes.community.domain.MemberStatus.BANNED
          AND tm.community.visibility = io.github.yagogefaell.asaltamontes.community.domain.CommunityVisibility.PUBLIC
    """)
    Page<CommunitySearchDto> findPublicCommunitiesOf(@Param("targetId") Long targetId, @Param("viewerId") Long viewerId,
                                                     Pageable pageable);

    @Query("""
        SELECT m.status FROM CommunityMember m
        WHERE m.community.id = :communityId AND m.userAccount.id = :userId
    """)
    Optional<MemberStatus> findStatus(@Param("communityId") Long communityId, @Param("userId") Long userId);

    /**
     * Her status, with her member row locked FOR SHARE (BUG-160): an expulsion in progress (which holds it FOR UPDATE)
     * commits first and is seen; one that starts later waits for the caller. Take it before any event lock, in the same
     * order as an expulsion (member, then events).
     */
    @Query(value = "SELECT status FROM community_members WHERE community_id = :communityId AND user_account_id = :userId FOR SHARE",
            nativeQuery = true)
    Optional<String> lockStatusForShare(@Param("communityId") Long communityId, @Param("userId") Long userId);

    /** Whether the user is the owner or a moderator of the community (and not banned). */
    @Query("""
        SELECT COUNT(m) > 0 FROM CommunityMember m
        WHERE m.community.id = :communityId AND m.userAccount.id = :userId
          AND m.role IN (io.github.yagogefaell.asaltamontes.community.domain.CommunityRole.OWNER,
                         io.github.yagogefaell.asaltamontes.community.domain.CommunityRole.MODERATOR)
          AND m.status <> io.github.yagogefaell.asaltamontes.community.domain.MemberStatus.BANNED
    """)
    boolean isModerator(@Param("communityId") Long communityId, @Param("userId") Long userId);

    /** T78 (D-062): owner or moderator (not banned) of a verified community that still exists, merged into none. */
    @Query("""
        SELECT COUNT(m) > 0 FROM CommunityMember m JOIN m.community c
        WHERE m.userAccount.id = :userId
          AND m.role IN (io.github.yagogefaell.asaltamontes.community.domain.CommunityRole.OWNER,
                         io.github.yagogefaell.asaltamontes.community.domain.CommunityRole.MODERATOR)
          AND m.status <> io.github.yagogefaell.asaltamontes.community.domain.MemberStatus.BANNED
          AND c.verifiedAt IS NOT NULL AND c.deletedAt IS NULL AND c.mergedIntoId IS NULL
    """)
    boolean isCaptainOfVerifiedCommunity(@Param("userId") Long userId);

    /** Username and role of the owner and moderators (not banned) among these users: the author badge of the chat (T20e). */
    @Query("""
        SELECT m.userAccount.username AS username, m.role AS role FROM CommunityMember m
        WHERE m.community.id = :communityId AND m.userAccount.username IN :usernames
          AND m.role IN (io.github.yagogefaell.asaltamontes.community.domain.CommunityRole.OWNER,
                         io.github.yagogefaell.asaltamontes.community.domain.CommunityRole.MODERATOR)
          AND m.status <> io.github.yagogefaell.asaltamontes.community.domain.MemberStatus.BANNED
    """)
    List<StaffRole> findStaffRoles(@Param("communityId") Long communityId, @Param("usernames") java.util.Collection<String> usernames);

    interface StaffRole {
        String getUsername();

        io.github.yagogefaell.asaltamontes.community.domain.CommunityRole getRole();
    }

    Optional<CommunityMember> findByCommunityIdAndUserAccountId(Long communityId, Long userId);

    /** Every community she has a row in, banned ones included (T24c). */
    @Query("SELECT m.community.id FROM CommunityMember m WHERE m.userAccount.id = :userId ORDER BY m.community.id")
    List<Long> findCommunityIdsOf(@Param("userId") Long userId);

    /** Who takes over a community whose owner is leaving for good: moderators first, then the oldest member; never banned. */
    @Query("""
        SELECT m FROM CommunityMember m
        WHERE m.community.id = :communityId AND m.userAccount.id <> :excludedUserId
          AND m.status <> io.github.yagogefaell.asaltamontes.community.domain.MemberStatus.BANNED
        ORDER BY CASE WHEN m.role = io.github.yagogefaell.asaltamontes.community.domain.CommunityRole.MODERATOR THEN 0 ELSE 1 END,
                 m.joinedAt, m.id
        """)
    List<CommunityMember> findSuccessors(@Param("communityId") Long communityId, @Param("excludedUserId") Long excludedUserId,
                                         org.springframework.data.domain.Limit limit);

    /** Her ban record: a ban of an account that no longer exists has no purpose. */
    @Modifying
    @Query("DELETE FROM CommunityMember cm WHERE cm.community.id = :communityId AND cm.userAccount.id = :userId")
    int deleteRow(@Param("communityId") Long communityId, @Param("userId") Long userId);

    /** The member's row with a write lock: moderation actions on the same member run one after the other. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT m FROM CommunityMember m
        WHERE m.community.id = :communityId AND m.userAccount.id = :userId
    """)
    Optional<CommunityMember> lockMember(@Param("communityId") Long communityId, @Param("userId") Long userId);

    /** Whether the user is the owner (and not banned). */
    @Query("""
        SELECT COUNT(m) > 0 FROM CommunityMember m
        WHERE m.community.id = :communityId AND m.userAccount.id = :userId
          AND m.role = io.github.yagogefaell.asaltamontes.community.domain.CommunityRole.OWNER
          AND m.status <> io.github.yagogefaell.asaltamontes.community.domain.MemberStatus.BANNED
    """)
    boolean isOwner(@Param("communityId") Long communityId, @Param("userId") Long userId);

    /** T59d: every member who is not banned, to announce an event of the community (V-3). */
    @Query("""
        SELECT m.userAccount.id FROM CommunityMember m
        WHERE m.community.id = :communityId
          AND m.status <> io.github.yagogefaell.asaltamontes.community.domain.MemberStatus.BANNED
    """)
    List<Long> findActiveMemberIds(@Param("communityId") Long communityId);

    /** User ids of the owner and the moderators: who gets the join requests. */
    @Query("""
        SELECT m.userAccount.id FROM CommunityMember m
        WHERE m.community.id = :communityId
          AND m.role IN (io.github.yagogefaell.asaltamontes.community.domain.CommunityRole.OWNER,
                         io.github.yagogefaell.asaltamontes.community.domain.CommunityRole.MODERATOR)
          AND m.status <> io.github.yagogefaell.asaltamontes.community.domain.MemberStatus.BANNED
    """)
    List<Long> findStaffUserIds(@Param("communityId") Long communityId);

    @Modifying
    @Query("""
        DELETE FROM CommunityMember cm 
        WHERE cm.community.id = :communityId 
          AND cm.userAccount.id = :userId
          AND cm.status <> io.github.yagogefaell.asaltamontes.community.domain.MemberStatus.BANNED
    """)
    int removeMember(@Param("communityId") Long communityId, @Param("userId") Long userId);

    /** The silence follows user + community, not the membership: it survives leaving and joining again (T20c). */
    @Modifying
    @Query(value = "INSERT INTO community_mutes (community_id, user_id) VALUES (:communityId, :userId) ON CONFLICT DO NOTHING",
           nativeQuery = true)
    int addMute(@Param("communityId") Long communityId, @Param("userId") Long userId);

    @Modifying
    @Query(value = "DELETE FROM community_mutes WHERE community_id = :communityId AND user_id = :userId", nativeQuery = true)
    int removeMute(@Param("communityId") Long communityId, @Param("userId") Long userId);

    @Query(value = "SELECT EXISTS (SELECT 1 FROM community_mutes WHERE community_id = :communityId AND user_id = :userId)",
           nativeQuery = true)
    boolean hasMute(@Param("communityId") Long communityId, @Param("userId") Long userId);

    @Modifying
    @Query("""
        DELETE FROM CommunityMember cm 
        WHERE cm.community.id = :communityId
    """)
    void deleteAllByCommunityId(@Param("communityId") Long communityId);

    /** BUG-152: a deleted community keeps only its bans, which go on keeping the expelled out of its past events. */
    @Modifying(flushAutomatically = true)
    @Query(value = "DELETE FROM community_members WHERE community_id = :communityId AND status <> 'BANNED'", nativeQuery = true)
    int deleteAllButBanned(@Param("communityId") Long communityId);
    /** T76: the current owner of a community, if any (read without a lock: the caller locks and re-checks). */
    @Query("""
        SELECT m.userAccount.id FROM CommunityMember m
        WHERE m.community.id = :communityId
          AND m.role = io.github.yagogefaell.asaltamontes.community.domain.CommunityRole.OWNER
    """)
    List<Long> findOwnerIds(@Param("communityId") Long communityId, org.springframework.data.domain.Limit limit);

    /** T76: the captains (not banned) as the panel sees them: owner first, then the designated ones, then by username. */
    @Query("""
        SELECT new io.github.yagogefaell.asaltamontes.community.repository.CommunityMemberRepository$AdminCaptainRow(
            u.username, u.profile.fullName, u.profile.profilePictureUrl, m.role, m.designatedAt,
            CASE WHEN u.verifiedAt IS NULL THEN false ELSE true END)
        FROM CommunityMember m
        JOIN m.userAccount u
        WHERE m.community.id = :communityId
          AND m.role IN (io.github.yagogefaell.asaltamontes.community.domain.CommunityRole.OWNER,
                         io.github.yagogefaell.asaltamontes.community.domain.CommunityRole.MODERATOR)
          AND m.status <> io.github.yagogefaell.asaltamontes.community.domain.MemberStatus.BANNED
        ORDER BY CASE WHEN m.role = io.github.yagogefaell.asaltamontes.community.domain.CommunityRole.OWNER THEN 0 ELSE 1 END,
                 CASE WHEN m.designatedAt IS NULL THEN 1 ELSE 0 END,
                 u.username
    """)
    List<AdminCaptainRow> findCaptainsForAdmin(@Param("communityId") Long communityId, org.springframework.data.domain.Limit limit);

    record AdminCaptainRow(String username, String fullName, String profilePictureUrl,
                           io.github.yagogefaell.asaltamontes.community.domain.CommunityRole role, java.time.Instant designatedAt,
                           boolean verified) {
    }

    /**
     * T76 (D-061.3): verified communities (alive, merged into none) whose owner is neither the association's account
     * ({@code association}, lowercase, and
     * with the ✓ of T77, so a lookalike that took the username does not pass) nor designated from the panel, or that have no owner. Oldest seal first; the
     * cursor is (verifiedAt, publicId) of the last row (epoch and nil UUID = from the start).
     */
    @Query("""
        SELECT new io.github.yagogefaell.asaltamontes.community.dto.AdminOwnerRuleWarningDto(
            c.publicId, c.slug, c.name, u.username, c.verifiedAt)
        FROM Community c
        LEFT JOIN CommunityMember m ON m.community.id = c.id
             AND m.role = io.github.yagogefaell.asaltamontes.community.domain.CommunityRole.OWNER
        LEFT JOIN m.userAccount u
        WHERE c.verifiedAt IS NOT NULL AND c.deletedAt IS NULL AND c.mergedIntoId IS NULL
          AND (m.id IS NULL OR (m.designatedAt IS NULL AND (LOWER(u.username) <> :association OR u.verifiedAt IS NULL)))
          AND (c.verifiedAt > :at OR (c.verifiedAt = :at AND c.publicId > :publicId))
        ORDER BY c.verifiedAt ASC, c.publicId ASC
    """)
    List<io.github.yagogefaell.asaltamontes.community.dto.AdminOwnerRuleWarningDto> findOwnerRuleWarnings(
            @Param("association") String association, @Param("at") java.time.Instant at, @Param("publicId") java.util.UUID publicId,
            org.springframework.data.domain.Limit limit);
}
