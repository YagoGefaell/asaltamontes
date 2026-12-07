package io.github.yagogefaell.asaltamontes.event.dto;

import java.time.Instant;
import java.util.UUID;

/** T79c: an event she was going to, celebrated, that still waits for her «¿Fuiste?». Only what the card needs. */
public record PendingAttendanceDto(UUID id, String title, Instant startsAt, String timezone) {}
