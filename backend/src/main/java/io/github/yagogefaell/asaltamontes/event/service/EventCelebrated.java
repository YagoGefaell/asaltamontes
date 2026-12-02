package io.github.yagogefaell.asaltamontes.event.service;

/** An event is over (start + duration, or 3 h): those going are asked «¿Fuiste?» (T79a, D-063). */
public record EventCelebrated(Long eventId) {}
