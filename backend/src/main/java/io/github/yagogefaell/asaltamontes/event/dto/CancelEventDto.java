package io.github.yagogefaell.asaltamontes.event.dto;

import jakarta.validation.constraints.Size;

public record CancelEventDto(
    @Size(max = 500, message = "{validation.reason.size500}")
    String reason
) {}
