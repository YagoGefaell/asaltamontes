package io.github.yagogefaell.asaltamontes.event.domain;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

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

/**
 * A recurring event (T80a, D-065): «Martes 19:00, Samil». Its occurrences are normal events with {@code series_id}; the
 * series keeps the day, the local time, the zone and the template the next ones are made from.
 */
@Entity
@Getter
@Setter
@NoArgsConstructor
@Table(name = "event_series")
public class EventSeries extends PublicIdEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "organizer_id", nullable = false, updatable = false)
    private UserAccount organizer;

    // Moves with a merge of communities (T66), like its events
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "community_id")
    private Community community;

    @Column(name = "hosted_by_community", nullable = false, updatable = false)
    private boolean hostedByCommunity;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10, updatable = false)
    private SeriesFrequency frequency;

    // Occurrence 0: the day of the week, and with BIWEEKLY which weeks
    @Column(name = "first_date", nullable = false)
    private LocalDate firstDate;

    @Column(name = "local_time", nullable = false)
    private LocalTime localTime;

    @Column(nullable = false, length = 40)
    private String timezone;

    // Last day an occurrence may fall on; null = no end
    @Column(name = "ends_on")
    private LocalDate endsOn;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private SeriesTemplate template;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at")
    private Instant updatedAt;

    // Cancelled by its organizer or ended by the system: no occurrences after it
    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @Version
    @Column(nullable = false)
    private long version;

    public boolean isActive() {
        return cancelledAt == null;
    }

    /** The local day of the occurrence with this index. */
    public LocalDate dateOf(int index) {
        return firstDate.plusWeeks((long) index * frequency.weeks());
    }

    /**
     * When the occurrence with this index starts: its day at the local time of the series in its zone, so a change of
     * daylight saving time keeps the time on the clock. A time that does not exist that day (the hour skipped in spring)
     * moves forward by the length of the gap, as {@link ZonedDateTime#of} does.
     */
    public Instant startOf(int index) {
        return ZonedDateTime.of(dateOf(index), localTime, ZoneId.of(timezone)).toInstant();
    }

    /** Whether an occurrence with this index still falls within the series. */
    public boolean includes(int index) {
        return endsOn == null || !dateOf(index).isAfter(endsOn);
    }

    @PrePersist
    protected void onCreate() {
        createdAt = Instant.now();
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = Instant.now();
    }
}
