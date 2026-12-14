package io.github.yagogefaell.asaltamontes.event.service;

import java.util.List;

/**
 * T87a (D-067.1): someone with no event behind her got a place; the organizer and the host (if any, and not herself) are
 * told «X viene por primera vez». Recipients are taken when it happens. Internal ids: never leaves the backend.
 */
public record FirstTimerJoined(Long eventId, Long userId, List<Long> recipientIds) {}
