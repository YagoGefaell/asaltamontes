package io.github.yagogefaell.asaltamontes.community.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * The place of a community (D-081): a town and the CENTRE of that town, as the place search gives them. Never the
 * position of whoever creates it: «Usar mi ubicación» turns it into her town before it is sent.
 */
public record PlaceInputDto(
    @NotBlank(message = "Elige el lugar de la comunidad")
    @Size(max = 80, message = "El lugar no puede superar los 80 caracteres")
    String name,

    @Size(max = 80, message = "La provincia no puede superar los 80 caracteres")
    String province,

    @NotBlank(message = "Elige el lugar de la comunidad")
    @Pattern(regexp = "^[A-Za-z]{2}$", message = "País no válido")
    String country,

    @NotNull(message = "Elige el lugar de la comunidad")
    @DecimalMin(value = "-90", message = "Latitud no válida")
    @DecimalMax(value = "90", message = "Latitud no válida")
    Double latitude,

    @NotNull(message = "Elige el lugar de la comunidad")
    @DecimalMin(value = "-180", message = "Longitud no válida")
    @DecimalMax(value = "180", message = "Longitud no válida")
    Double longitude
) {
}
