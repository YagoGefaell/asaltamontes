package io.github.yagogefaell.asaltamontes.community.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** T76: who the administration designates as coordinator, or makes the owner. */
public record AdminCaptainInputDto(
    @NotBlank(message = "Indica la usuaria")
    @Size(max = 50, message = "El nombre de usuaria no es válido")
    String username
) {}
