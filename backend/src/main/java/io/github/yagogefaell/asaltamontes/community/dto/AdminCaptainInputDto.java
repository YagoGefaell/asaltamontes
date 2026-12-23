package io.github.yagogefaell.asaltamontes.community.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** T76: who the administration designates as coordinator, or makes the owner. */
public record AdminCaptainInputDto(
    @NotBlank(message = "{validation.captain.username.required}")
    @Size(max = 50, message = "{validation.captain.username.invalid}")
    String username
) {}
