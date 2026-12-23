package io.github.yagogefaell.asaltamontes.event.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import io.github.yagogefaell.asaltamontes.common.exceptions.BadRequestException;
import io.github.yagogefaell.asaltamontes.common.i18n.MessageKey;
import io.github.yagogefaell.asaltamontes.event.domain.EventLevel;
import io.github.yagogefaell.asaltamontes.event.domain.EventTerrain;
import io.github.yagogefaell.asaltamontes.event.domain.EventType;

/** Filters of an event listing (T15c). A null field does not filter. */
public record EventFilter(
    Instant from,
    Instant to,
    EventType type,
    UUID communityId,
    String city,
    BigDecimal minDistance,
    BigDecimal maxDistance,
    Double minLat,
    Double maxLat,
    Double minLng,
    Double maxLng,
    boolean organizerMe,
    boolean attendingMe,
    String q,
    boolean followedByMe,
    // Internal (never a request parameter): events organized by this user, for the profile of another user (T31b)
    Long organizerKey,
    // T84: level, terrain, pace, tag and time of day; null = none of them
    Traits traits
) {

    /** Without the filters of T84. */
    public EventFilter(Instant from, Instant to, EventType type, UUID communityId, String city, BigDecimal minDistance,
            BigDecimal maxDistance, Double minLat, Double maxLat, Double minLng, Double maxLng, boolean organizerMe,
            boolean attendingMe, String q, boolean followedByMe, Long organizerKey) {
        this(from, to, type, communityId, city, minDistance, maxDistance, minLat, maxLat, minLng, maxLng, organizerMe,
                attendingMe, q, followedByMe, organizerKey, null);
    }

    public EventFilter withTraits(Traits newTraits) {
        return new EventFilter(from, to, type, communityId, city, minDistance, maxDistance, minLat, maxLat, minLng, maxLng,
                organizerMe, attendingMe, q, followedByMe, organizerKey, newTraits);
    }

    /**
     * T84 (D-066.2): what kind of event she is looking for. A null field does not filter.
     * <ul>
     *   <li>{@code level}: events for that level or for every level ({@code ALL}, or none set). {@code ALL} alone: only
     *       the ones for every level.</li>
     *   <li>{@code terrain}: that terrain.</li>
     *   <li>{@code paceSPerKm}: her pace; an event without pace is for every pace, one with a range takes it when it falls
     *       inside (an open end does not limit).</li>
     *   <li>{@code tag}: slug of an active tag.</li>
     *   <li>{@code timeOfDay}: when it starts, in the time zone of the event.</li>
     * </ul>
     */
    public record Traits(EventLevel level, EventTerrain terrain, Integer paceSPerKm, String tag, TimeOfDay timeOfDay) {

        /** Null when none is given, so the query stays as it was. */
        public static Traits of(EventLevel level, EventTerrain terrain, Integer paceSPerKm, String tag, TimeOfDay timeOfDay) {
            String slug = tag == null || tag.isBlank() ? null : tag.strip().toLowerCase(java.util.Locale.ROOT);
            if (level == null && terrain == null && paceSPerKm == null && slug == null && timeOfDay == null) {
                return null;
            }
            return new Traits(level, terrain, paceSPerKm, slug, timeOfDay);
        }
    }

    /**
     * T84: part of the day an event starts in, local time: morning from 05:00 to 13:59, afternoon from 14:00 to 19:59 and
     * evening from 20:00 to 04:59.
     */
    public enum TimeOfDay {
        MORNING(5, 14),
        AFTERNOON(14, 20),
        EVENING(20, 5);

        /** First hour inside, first hour outside (EVENING goes past midnight). */
        public final int fromHour;
        public final int toHour;

        TimeOfDay(int fromHour, int toHour) {
            this.fromHour = fromHour;
            this.toHour = toHour;
        }
    }

    /** From the raw query parameters: organizer, attending and followedBy only accept "me". */
    public static EventFilter of(Instant from, Instant to, EventType type, UUID communityId,
            String city, BigDecimal minDistance, BigDecimal maxDistance, Double minLat, Double maxLat,
            Double minLng, Double maxLng, String organizer, String attending, String q, String followedBy) {
        return new EventFilter(from, to, type, communityId, city, minDistance, maxDistance,
                minLat, maxLat, minLng, maxLng, isMe("organizer", organizer), isMe("attending", attending),
                q == null || q.isBlank() ? null : q.strip(), isMe("followedBy", followedBy), null);
    }

    private static boolean isMe(String name, String value) {
        if (value == null) {
            return false;
        }
        if (!"me".equals(value)) {
            throw new BadRequestException(MessageKey.of("event.filter.onlyMe", name));
        }
        return true;
    }
}
