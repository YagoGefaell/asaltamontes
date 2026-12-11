package io.github.yagogefaell.asaltamontes.community.domain;

import java.time.LocalDateTime;

import io.github.yagogefaell.asaltamontes.common.identifier.PublicIdEntity;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "communities")
public class Community extends PublicIdEntity {

    public Community(String name, String slug, String description, String imageUrl, UserAccount createdBy) {
        this.name = name;
        this.slug = slug;
        this.description = description;
        this.imageUrl = imageUrl;
        this.createdBy = createdBy;
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Unique regardless of case (index on lower(name), V4)
    @Column(nullable = false, length = 100)
    private String name;

    // Identifier in URLs (T14)
    @Column(nullable = false, unique = true, length = 120)
    private String slug;

    @Column(columnDefinition = "TEXT")
    private String description;

    /** URL of the "medium" variant of {@link #coverMediaId}, or a legacy external URL when that is null. */
    @Column(name = "image_url")
    private String imageUrl;

    @Column(name = "cover_media_id")
    private java.util.UUID coverMediaId;

    @jakarta.persistence.Enumerated(jakarta.persistence.EnumType.STRING)
    @Column(nullable = false, length = 10)
    private CommunityVisibility visibility = CommunityVisibility.PUBLIC;

    @Column(length = 80)
    private String city;

    @Column(length = 80)
    private String province;

    /**
     * T82 (D-081): the zone its place falls in, set by the backend (never chosen); null outside every zone. Old
     * communities without place keep the one their name gave them in V60.
     */
    @Column(name = "zone_id")
    private Long zoneId;

    /** D-081: centre of its town (city), never anybody's position; both null for an old community without place. */
    @Column
    private Double latitude;

    @Column
    private Double longitude;

    /** D-081: ISO 3166-1 alpha-2 of its town. */
    @Column(length = 2)
    private String country;

    @Column(name = "member_count", nullable = false)
    private Long memberCount = 1L;

    // T94 (D-075): who sees its events, PUBLIC or COMMUNITY; only the owner changes it
    @jakarta.persistence.Enumerated(jakarta.persistence.EnumType.STRING)
    @Column(name = "event_visibility", nullable = false, length = 20)
    private io.github.yagogefaell.asaltamontes.event.domain.EventVisibility eventVisibility = io.github.yagogefaell.asaltamontes.event.domain.EventVisibility.PUBLIC;

    // T95 (Yago, #418): with members-only events, may any member open one to everyone? By default only its captains
    @Column(name = "members_open_events", nullable = false)
    private boolean membersOpenEvents;

    /** Set by an admin when she approves the request for the seal (T33); null = not verified. Never leaves the API as a date. */
    @Column(name = "verified_at")
    private java.time.Instant verifiedAt;

    /** T66: set when an admin merged it into another community; its slug then redirects there. Never leaves the API. */
    @Column(name = "merged_into_id")
    private Long mergedIntoId;

    // BUG-152: deleted, kept as a hidden row so its events keep who could see them and its bans still apply
    @Column(name = "deleted_at")
    private java.time.LocalDateTime deletedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by_id", nullable = false)
    private UserAccount createdBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}