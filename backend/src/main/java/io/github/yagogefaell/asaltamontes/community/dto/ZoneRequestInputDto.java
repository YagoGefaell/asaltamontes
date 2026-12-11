package io.github.yagogefaell.asaltamontes.community.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** «Mi zona no está» (T82): the place she asks for. */
public record ZoneRequestInputDto(
    @NotBlank(message = "Escribe tu zona")
    @Size(max = 80, message = "La zona no puede superar los 80 caracteres")
    String name
) {
}
