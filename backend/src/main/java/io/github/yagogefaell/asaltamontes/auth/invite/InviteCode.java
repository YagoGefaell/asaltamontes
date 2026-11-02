package io.github.yagogefaell.asaltamontes.auth.invite;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import io.github.yagogefaell.asaltamontes.common.identifier.PublicIdEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** An invitation code (T25a). Only the hash of the code is stored; {@code usedCount} is changed by an atomic UPDATE. */
@Entity
@Getter
@Setter
@NoArgsConstructor
@Table(name = "invite_codes")
public class InviteCode extends PublicIdEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "code_hash", nullable = false, updatable = false)
    private String codeHash;

    @Column(name = "created_by", updatable = false)
    private Long createdBy;

    @Column(name = "max_uses", nullable = false, updatable = false)
    private int maxUses;

    @Column(name = "used_count", nullable = false, insertable = false, updatable = false)
    private int usedCount;

    @Column(name = "expires_at", updatable = false)
    private Instant expiresAt;

    @Column(name = "revoked_at", insertable = false)
    private Instant revokedAt;

    @Column(length = 200, updatable = false)
    private String note;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            // Microseconds, like the column, so the pagination cursor compares equal
            createdAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
        }
    }
}
