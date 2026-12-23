package io.github.yagogefaell.asaltamontes.event.dto;

import jakarta.validation.constraints.Size;

/** T87a: who hosts the event (her username); null or blank leaves it without host. */
public record EventHostDto(
    @Size(max = 50, message = "{validation.username.invalid}")
    String username
) {}
