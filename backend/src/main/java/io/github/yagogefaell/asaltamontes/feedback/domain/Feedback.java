package io.github.yagogefaell.asaltamontes.feedback.domain;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import io.github.yagogefaell.asaltamontes.common.identifier.PublicIdEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** A piece of feedback from a tester (T25d). Plain text; the author is internal and no IP is kept. */
@Entity
@Getter
@Setter
@NoArgsConstructor
@Table(name = "feedback")
public class Feedback extends PublicIdEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", updatable = false)
    private Long userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private FeedbackCategory category;

    @Column(nullable = false, updatable = false, length = 2000)
    private String message;

    @Column(name = "page_url", updatable = false, length = 200)
    private String pageUrl;

    @Column(name = "user_agent", updatable = false, length = 200)
    private String userAgent;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private FeedbackStatus status = FeedbackStatus.NEW;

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
