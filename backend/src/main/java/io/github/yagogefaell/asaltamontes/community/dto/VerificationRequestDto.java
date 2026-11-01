package io.github.yagogefaell.asaltamontes.community.dto;

import java.time.Instant;

import io.github.yagogefaell.asaltamontes.community.domain.VerificationStatus;

/** The owner's last request. {@code canRequestAgainAt} is only set after a rejection (cooldown). */
public record VerificationRequestDto(
    VerificationStatus status,
    String reason,
    String link,
    String resolutionNote,
    Instant createdAt,
    Instant resolvedAt,
    Instant canRequestAgainAt
) {}
