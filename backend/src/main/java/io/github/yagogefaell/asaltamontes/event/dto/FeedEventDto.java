package io.github.yagogefaell.asaltamontes.event.dto;

import java.time.Instant;

/**
 * An event card in the home feed (T59c, V-2). {@code at} places it among the posts: when it was published, or (kind
 * {@code TOMORROW}) the start of the day before it, in its own zone, when it comes back with «Mañana».
 */
public record FeedEventDto(EventSummaryDto event, Instant at, Kind kind) {

    public enum Kind { PUBLISHED, TOMORROW }
}
