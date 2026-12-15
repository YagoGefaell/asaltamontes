package io.github.yagogefaell.asaltamontes.event.domain;

import java.math.BigDecimal;
import java.time.Instant;

import io.github.yagogefaell.asaltamontes.common.identifier.PublicIdEntity;
import io.github.yagogefaell.asaltamontes.community.domain.Community;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** An event of any {@link EventType} (T15, T57a). Times are instants; {@code timezone} is the one shown to users. */
@Entity
@Getter
@Setter
@NoArgsConstructor
@Table(name = "events")
public class Event extends PublicIdEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 120)
    private String title;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EventType type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EventStatus status = EventStatus.SCHEDULED;

    @Column(name = "starts_at", nullable = false)
    private Instant startsAt;

    @Column(name = "ends_at")
    private Instant endsAt;

    @Column(nullable = false, length = 40)
    private String timezone;

    @Column(name = "meeting_point_name", length = 200)
    private String meetingPointName;

    private Double latitude;

    private Double longitude;

    @Column(length = 80)
    private String city;

    @Column(name = "distance_km", precision = 5, scale = 1)
    private BigDecimal distanceKm;

    @Column(name = "elevation_gain_m")
    private Integer elevationGainM;

    // D-052.2: required to publish from T57b on
    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private EventLevel level;

    @Enumerated(EnumType.STRING)
    @Column(length = 10)
    private EventTerrain terrain;

    // Pace range in seconds per km (SI, D-019): 390-420 is 6:30-7:00 min/km
    @Column(name = "pace_min_s_per_km")
    private Integer paceMinSPerKm;

    @Column(name = "pace_max_s_per_km")
    private Integer paceMaxSPerKm;

    @Column(name = "no_one_left_behind", nullable = false)
    private boolean noOneLeftBehind;

    // Estimated duration; endsAt is derived from it (T57a)
    @Column(name = "duration_min")
    private Integer durationMin;

    // T79a: when it was over and «¿Fuiste?» went out. Written only by EventAttendanceJob (and cleared when the start
    // moves), never by saving the entity
    @Column(name = "celebrated_at", insertable = false, updatable = false)
    private Instant celebratedAt;

    @Column(name = "route_url", length = 500)
    private String routeUrl;

    // Registration page of a race
    @Column(name = "external_url", length = 500)
    private String externalUrl;

    // Signed by the community («Quedada de Asaltamontes Vigo ✓»): only its staff can set it (Yago, 2026-11-30)
    @Column(name = "hosted_by_community", nullable = false, updatable = false)
    private boolean hostedByCommunity;

    // null = no limit
    private Integer capacity;

    // GOING attendees. Only the bulk UPDATEs of EventRepository change it (T15b): saving the entity never writes
    // it, so an edit loaded before someone joined cannot put the old number back
    @Column(name = "attendee_count", nullable = false, updatable = false)
    private int attendeeCount = 0;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EventVisibility visibility;

    // T95 (D-076): chosen on purpose for this event; a change of the setting of its community or organizer keeps it
    @Column(name = "visibility_custom", nullable = false)
    private boolean visibilityCustom;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "community_id")
    private Community community;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "organizer_id", nullable = false)
    private UserAccount organizer;

    // T80a (D-065): an occurrence of a series, and which one (0, 1, 2... in date order)
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "series_id")
    private EventSeries series;

    @Column(name = "series_index")
    private Integer seriesIndex;

    // Edited by hand: an edit of the series no longer changes it
    @Column(name = "series_detached", nullable = false)
    private boolean seriesDetached;

    // T87a (D-067.1): the host, chosen by the organizer among the people going (or herself). Null when there is none, and
    // emptied when she leaves
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "host_id")
    private UserAccount host;

    // T87a «Qué saber»: photo of the meeting point (media id + URL of its medium variant, T17c), what to bring, a stop on
    // the way (with an optional note) and where they regroup
    @Column(name = "meeting_point_photo_media_id")
    private java.util.UUID meetingPointPhotoMediaId;

    @Column(name = "meeting_point_photo_url")
    private String meetingPointPhotoUrl;

    @Column(name = "what_to_bring", length = 300)
    private String whatToBring;

    @Column(name = "has_stop", nullable = false)
    private boolean hasStop;

    @Column(name = "stop_note", length = 120)
    private String stopNote;

    @Column(name = "regroup_point", length = 200)
    private String regroupPoint;

    @Column(name = "image_url")
    private String imageUrl;

    @Column(name = "cancel_reason", length = 500)
    private String cancelReason;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at")
    private Instant updatedAt;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    /** T59c: when it went from draft (or new) to published; null for a draft. Places its card in the home feed. */
    @Setter(lombok.AccessLevel.NONE)
    @Column(name = "published_at")
    private Instant publishedAt;

    // Two people editing at once: the second save fails (409) instead of overwriting the first
    @Version
    @Column(nullable = false)
    private long version;

    /** Publishing a draft (T57b) is the moment of publication of the feed (T59c), not when the draft was written. */
    public void setStatus(EventStatus status) {
        if (status == EventStatus.SCHEDULED && this.status == EventStatus.DRAFT) {
            publishedAt = Instant.now();
        }
        this.status = status;
    }

    @PrePersist
    protected void onCreate() {
        createdAt = Instant.now();
        if (status != EventStatus.DRAFT && publishedAt == null) {
            publishedAt = createdAt;
        }
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = Instant.now();
    }
}
