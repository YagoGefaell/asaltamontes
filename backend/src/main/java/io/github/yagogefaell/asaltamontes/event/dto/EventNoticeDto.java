package io.github.yagogefaell.asaltamontes.event.dto;

import io.github.yagogefaell.asaltamontes.event.domain.EventNoticeTemplate;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** T88: «Avisar a las apuntadas»: one of the templates and, optionally, a short line of her own. */
public record EventNoticeDto(
        @NotNull(message = "Elige un aviso") EventNoticeTemplate template,
        @Size(max = 200, message = "El detalle no puede superar los 200 caracteres") String note) {}
