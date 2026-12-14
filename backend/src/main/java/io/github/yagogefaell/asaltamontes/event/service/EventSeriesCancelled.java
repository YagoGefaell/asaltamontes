package io.github.yagogefaell.asaltamontes.event.service;

import java.util.List;

/**
 * T80a: a series was cancelled (by its organizer or by the system) and with it these occurrences, soonest first. One
 * notice per person, however many of them she was in, as in {@link EventSeriesUpdated}. {@code actorId} as in
 * {@link EventCancelled}.
 */
public record EventSeriesCancelled(List<Long> eventIds, String reason, Long actorId) {}
