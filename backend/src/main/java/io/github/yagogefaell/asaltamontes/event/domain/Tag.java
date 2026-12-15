package io.github.yagogefaell.asaltamontes.event.domain;

import java.time.LocalDateTime;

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

/**
 * A tag of the closed list of events (T84, D-066.6): «Con café», «Cuestas»… The administration adds, renames, reorders and
 * deactivates them; they are never deleted. The API names one by its {@code slug}, fixed when created.
 */
@Entity
@Getter
@Setter
@NoArgsConstructor
@Table(name = "tags")
public class Tag {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 40, updatable = false)
    private String slug;

    @Column(nullable = false, length = 40)
    private String name;

    @Column(nullable = false)
    private int position;

    /** Inactive: it cannot be chosen nor filtered by, and the events that have it do not show it. */
    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }
}
