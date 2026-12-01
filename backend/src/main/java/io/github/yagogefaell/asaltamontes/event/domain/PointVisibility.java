package io.github.yagogefaell.asaltamontes.event.domain;

/**
 * Who sees the exact meeting point (T61, brief §4): everybody, or only those going, the organizer and the staff of its
 * community, the rest seeing a zone of {@link ApproximatePoint#RADIUS_M} around a shifted centre.
 */
public enum PointVisibility {
    EXACT,
    APPROXIMATE
}
