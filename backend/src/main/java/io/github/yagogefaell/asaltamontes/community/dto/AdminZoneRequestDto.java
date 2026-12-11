package io.github.yagogefaell.asaltamontes.community.dto;

import java.time.LocalDateTime;
import java.util.UUID;

/** One row of the queue of zone requests in the panel (T82). The name is plain text. */
public record AdminZoneRequestDto(UUID id, String name, String requesterUsername, LocalDateTime createdAt) {
}
