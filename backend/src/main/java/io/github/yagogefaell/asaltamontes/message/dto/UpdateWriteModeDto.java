package io.github.yagogefaell.asaltamontes.message.dto;

import io.github.yagogefaell.asaltamontes.message.domain.ChatWriteMode;
import jakarta.validation.constraints.NotNull;

/** T37: ALL (everybody writes) or STAFF (only the moderation, the organizer or the admins). */
public record UpdateWriteModeDto(
    @NotNull(message = "El modo de escritura es obligatorio")
    ChatWriteMode writeMode
) {}
