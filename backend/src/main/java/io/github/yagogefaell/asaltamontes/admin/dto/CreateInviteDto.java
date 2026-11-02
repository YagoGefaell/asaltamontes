package io.github.yagogefaell.asaltamontes.admin.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

/** {@code maxUses} defaults to 1; {@code expiresInDays} null = never expires. */
public record CreateInviteDto(
    @Min(value = 1, message = "Usos mínimos: 1") @Max(value = 1000, message = "Usos máximos: 1000") Integer maxUses,
    @Min(value = 1, message = "Caducidad mínima: 1 día") @Max(value = 365, message = "Caducidad máxima: 365 días") Integer expiresInDays,
    @Size(max = 200, message = "Nota demasiado larga") String note
) {}
