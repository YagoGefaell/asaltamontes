package io.github.yagogefaell.asaltamontes.event.dto;

import jakarta.validation.constraints.NotNull;

/** «¿Fuiste?» (T79a): yes or no. Without confirming is not something to send: it is the absence of an answer. */
public record AttendanceDto(@NotNull(message = "{validation.attendance.required}") Boolean attended) {}
