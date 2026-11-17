package io.github.yagogefaell.asaltamontes.push.dto;

import io.github.yagogefaell.asaltamontes.push.domain.PushChannel;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Removal by token, for the client that logs out and does not keep the public id of its device. */
public record UnregisterPushDeviceRequest(
    @NotNull(message = "Canal requerido")
    PushChannel channel,

    @NotBlank(message = "Token requerido")
    @Size(max = 1024, message = "Token demasiado largo")
    String token
) {}
