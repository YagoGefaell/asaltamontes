package io.github.yagogefaell.asaltamontes.push.dto;

import io.github.yagogefaell.asaltamontes.push.domain.PushChannel;
import io.github.yagogefaell.asaltamontes.push.domain.PushPlatform;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Registers (or refreshes) a device. {@code token} is the Expo push token or the endpoint of the browser's push
 * subscription; {@code p256dh} and {@code auth} are the keys of that subscription, required for WEB_PUSH only.
 */
public record RegisterPushDeviceRequest(
    @NotNull(message = "Canal requerido")
    PushChannel channel,

    @NotBlank(message = "Token requerido")
    @Size(max = 1024, message = "Token demasiado largo")
    String token,

    @Size(max = 128, message = "Clave no válida")
    @Pattern(regexp = "^[A-Za-z0-9_-]*$", message = "Clave no válida")
    String p256dh,

    @Size(max = 128, message = "Clave no válida")
    @Pattern(regexp = "^[A-Za-z0-9_-]*$", message = "Clave no válida")
    String auth,

    @NotNull(message = "Plataforma requerida")
    PushPlatform platform,

    @Size(max = 80, message = "Nombre del dispositivo demasiado largo")
    @Pattern(regexp = "^[^\\p{Cntrl}]*$", message = "Nombre del dispositivo no válido")
    String label
) {}
