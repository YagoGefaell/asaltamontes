package io.github.yagogefaell.asaltamontes.community.dto;

import java.time.Instant;
import java.util.UUID;

/** T76 (D-061.3): a verified community whose owner is neither the association's account nor a designated coordinator. */
public record AdminOwnerRuleWarningDto(
    UUID id,
    String slug,
    String name,
    String ownerUsername,
    Instant verifiedAt
) {}
