package io.github.yagogefaell.asaltamontes.push.dto;

import java.time.Instant;
import java.util.UUID;

import io.github.yagogefaell.asaltamontes.push.domain.PushChannel;
import io.github.yagogefaell.asaltamontes.push.domain.PushPlatform;

/** A device of the caller. The token and the keys are capabilities to push to it and are never returned. */
public record PushDeviceDto(UUID publicId, PushChannel channel, PushPlatform platform, String label,
                            Instant createdAt, Instant lastUsedAt) {
}
