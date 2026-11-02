package io.github.yagogefaell.asaltamontes.auth.invite;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface InviteCodeRepository extends JpaRepository<InviteCode, Long> {

    /**
     * The redemption: a single conditional UPDATE, so two simultaneous registrations with the last use cannot both win
     * (the second waits for the row lock and then re-evaluates the condition). Returns 0 for a code that does not
     * exist, is expired, revoked or used up, without saying which.
     */
    @Modifying
    @Query(value = """
            UPDATE invite_codes SET used_count = used_count + 1
            WHERE code_hash = :hash AND used_count < max_uses AND revoked_at IS NULL
              AND (expires_at IS NULL OR expires_at > :now)
            """, nativeQuery = true)
    int redeem(@Param("hash") String hash, @Param("now") Instant now);

    @Query("select c.id from InviteCode c where c.codeHash = :hash")
    Optional<Long> findIdByHash(@Param("hash") String hash);

    @Query("select c.id from InviteCode c where c.publicId = :publicId")
    Optional<Long> findIdByPublicId(@Param("publicId") UUID publicId);

    /** Revokes only if it was not revoked yet; 0 means already revoked. */
    @Modifying
    @Query("update InviteCode c set c.revokedAt = :now where c.id = :id and c.revokedAt is null")
    int revoke(@Param("id") Long id, @Param("now") Instant now);

    record Row(UUID id, int maxUses, int usedCount, Instant expiresAt, Instant revokedAt, String note,
               Instant createdAt, String createdBy, Long internalId) {
    }

    String ROW = """
            select new io.github.yagogefaell.asaltamontes.auth.invite.InviteCodeRepository$Row(c.publicId, c.maxUses,
                c.usedCount, c.expiresAt, c.revokedAt, c.note, c.createdAt, u.username, c.id)
            from InviteCode c left join UserAccount u on u.id = c.createdBy
            """;

    @Query(ROW + " order by c.createdAt desc, c.publicId desc")
    List<Row> firstPage(Limit limit);

    @Query(ROW + " where c.createdAt < :at or (c.createdAt = :at and c.publicId < :after) order by c.createdAt desc, c.publicId desc")
    List<Row> pageBefore(@Param("at") Instant at, @Param("after") UUID after, Limit limit);

    record Redeemer(Long inviteId, String username, Instant redeemedAt) {
    }

    @Query("""
            select new io.github.yagogefaell.asaltamontes.auth.invite.InviteCodeRepository$Redeemer(r.inviteId, u.username, r.redeemedAt)
            from InviteRedemption r join UserAccount u on u.id = r.userId
            where r.inviteId in :ids order by r.redeemedAt
            """)
    List<Redeemer> redeemers(@Param("ids") Collection<Long> ids);
}
