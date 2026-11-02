package io.github.yagogefaell.asaltamontes.community.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RejectVerificationDto(
    @NotBlank(message = "Indica el motivo del rechazo")
    @Size(max = 500, message = "El motivo no puede superar los 500 caracteres")
    String note
) {}
