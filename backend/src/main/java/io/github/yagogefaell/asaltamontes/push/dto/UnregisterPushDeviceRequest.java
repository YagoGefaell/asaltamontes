package io.github.yagogefaell.asaltamontes.push.dto;

import io.github.yagogefaell.asaltamontes.push.domain.PushChannel;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Removal by token, for the client that logs out and does not keep the public id of its device. */
public record UnregisterPushDeviceRequest(
    @NotNull(message = "{validation.push.channel.required}")
    PushChannel channel,

    @NotBlank(message = "{validation.push.token.required}")
    @Size(max = 1024, message = "{validation.push.token.size}")
    String token
) {}
