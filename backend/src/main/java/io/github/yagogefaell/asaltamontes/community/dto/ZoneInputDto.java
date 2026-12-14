package io.github.yagogefaell.asaltamontes.community.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** A zone created or edited from the panel (T82); every field is sent, also when editing. */
public record ZoneInputDto(
    @NotBlank(message = "El nombre de la zona es obligatorio")
    @Size(max = 80, message = "El nombre no puede superar los 80 caracteres")
    String name,

    @NotNull(message = "La latitud es obligatoria")
    @DecimalMin(value = "-90", message = "Latitud no válida")
    @DecimalMax(value = "90", message = "Latitud no válida")
    Double centerLat,

    @NotNull(message = "La longitud es obligatoria")
    @DecimalMin(value = "-180", message = "Longitud no válida")
    @DecimalMax(value = "180", message = "Longitud no válida")
    Double centerLng,

    @NotNull(message = "El radio es obligatorio")
    @DecimalMin(value = "0.1", message = "El radio va de 0,1 a 500 km")
    @DecimalMax(value = "500", message = "El radio va de 0,1 a 500 km")
    Double radiusKm,

    @NotBlank(message = "El país es obligatorio")
    @Pattern(regexp = "^[A-Za-z]{2}$", message = "El país es un código de dos letras (ES, PT…)")
    String country,

    // Absent = active
    Boolean active
) {
}
