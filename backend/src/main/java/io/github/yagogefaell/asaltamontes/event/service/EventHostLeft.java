package io.github.yagogefaell.asaltamontes.event.service;

/** T87a: the host left the event, so it has none now; the organizer is told. Internal ids: never leaves the backend. */
public record EventHostLeft(Long eventId, Long hostId, Long organizerId) {}
