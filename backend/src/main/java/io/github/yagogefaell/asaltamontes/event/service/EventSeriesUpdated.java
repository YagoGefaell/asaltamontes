package io.github.yagogefaell.asaltamontes.event.service;

import java.util.List;

/**
 * T80a: an edit of a series changed what attendees care about in several of its occurrences (soonest first). One notice
 * per person, however many of them she is in (D-065: one thing, one notification), opening the first one she is in.
 * {@code changedFields} as in {@link EventUpdated}.
 */
public record EventSeriesUpdated(List<Long> eventIds, Long actorId, List<String> changedFields) {}
