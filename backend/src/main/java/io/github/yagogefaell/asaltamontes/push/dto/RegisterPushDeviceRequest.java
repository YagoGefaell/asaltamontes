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
    @NotNull(message = "{validation.push.channel.required}")
    PushChannel channel,

    @NotBlank(message = "{validation.push.token.required}")
    @Size(max = 1024, message = "{validation.push.token.size}")
    String token,

    @Size(max = 128, message = "{validation.push.key.invalid}")
    @Pattern(regexp = "^[A-Za-z0-9_-]*$", message = "{validation.push.key.invalid}")
    String p256dh,

    @Size(max = 128, message = "{validation.push.key.invalid}")
    @Pattern(regexp = "^[A-Za-z0-9_-]*$", message = "{validation.push.key.invalid}")
    String auth,

    @NotNull(message = "{validation.push.platform.required}")
    PushPlatform platform,

    @Size(max = 80, message = "{validation.push.deviceName.size}")
    @Pattern(regexp = "^[^\\p{Cntrl}]*$", message = "{validation.push.deviceName.invalid}")
    String label
) {}
