package io.github.yagogefaell.asaltamontes.push.domain;

import java.time.Instant;

import io.github.yagogefaell.asaltamontes.common.identifier.PublicIdEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;

/**
 * A device of a user that can receive push notifications (T42a). Written with an upsert by
 * {@code PushDeviceService}; this mapping is for reading (the list, and the dispatcher of T42b).
 */
@Entity
@Getter
@Table(name = "push_devices")
public class PushDevice extends PublicIdEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PushChannel channel;

    /** Expo token or Web Push endpoint. Never leaves the backend. */
    @Column(nullable = false, length = 1024)
    private String token;

    @Column(length = 128)
    private String p256dh;

    @Column(length = 128)
    private String auth;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private PushPlatform platform;

    @Column(length = 80)
    private String label;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "last_used_at", nullable = false, insertable = false, updatable = false)
    private Instant lastUsedAt;
}
