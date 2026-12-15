package io.github.yagogefaell.asaltamontes.event.service;

/**
 * T80c (D-065.4b): a member of a series went to several occurrences in a row without confirming she was there, and is
 * asked «¿Sigues en la serie?». {@code eventId}: the next occurrence, which the notification opens.
 */
public record SeriesStillInAsked(Long eventId, Long userId) {}
