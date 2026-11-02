package io.github.yagogefaell.asaltamontes.auth.invite;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** The code with which an account was created (T25a). Internal: never serialized. */
@Entity
@Getter
@NoArgsConstructor
@Table(name = "invite_redemptions")
public class InviteRedemption {

    @Id
    @Column(name = "user_id")
    private Long userId;

    @Column(name = "invite_id", nullable = false)
    private Long inviteId;

    @Column(name = "redeemed_at", nullable = false, insertable = false, updatable = false)
    private Instant redeemedAt;

    public InviteRedemption(Long userId, Long inviteId) {
        this.userId = userId;
        this.inviteId = inviteId;
    }
}
