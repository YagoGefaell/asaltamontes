package io.github.yagogefaell.asaltamontes.event.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * A tag created or edited from the panel (T84): renamed, reordered or (de)activated. The slug is set from the name when it
 * is created and never changes.
 */
public record TagInputDto(
    @NotBlank(message = "El nombre de la etiqueta es obligatorio")
    @Size(max = 40, message = "El nombre no puede superar los 40 caracteres")
    String name,

    // Absent: last when created, as it was when edited
    @Min(value = 0, message = "Orden no válido") @Max(value = 10000, message = "Orden no válido")
    Integer position,

    // Absent: active when created, as it was when edited
    Boolean active
) {
}
