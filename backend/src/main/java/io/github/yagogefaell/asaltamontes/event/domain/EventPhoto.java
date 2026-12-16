package io.github.yagogefaell.asaltamontes.event.domain;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * T89a: a photo of an event, uploaded by someone who confirmed she went. Known outside by its media id (D-021: the
 * bigint id never leaves the API). Ids and not relations, like {@code PostMedia}: it is read through projections.
 */
@Entity
@Getter
@NoArgsConstructor
@Table(name = "event_photos")
public class EventPhoto {

    public EventPhoto(Long eventId, UUID mediaId, Long uploaderId) {
        this.eventId = eventId;
        this.mediaId = mediaId;
        this.uploaderId = uploaderId;
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "event_id", nullable = false, updatable = false)
    private Long eventId;

    @Column(name = "media_id", nullable = false, updatable = false)
    private UUID mediaId;

    @Column(name = "uploader_id", nullable = false, updatable = false)
    private Long uploaderId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    protected void onCreate() {
        createdAt = Instant.now();
    }
}
