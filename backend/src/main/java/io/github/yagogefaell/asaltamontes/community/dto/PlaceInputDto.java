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
    @NotBlank(message = "{validation.community.place.required}")
    @Size(max = 80, message = "{validation.place.name.size}")
    String name,

    @Size(max = 80, message = "{validation.place.province.size}")
    String province,

    @NotBlank(message = "{validation.community.place.required}")
    @Pattern(regexp = "^[A-Za-z]{2}$", message = "{validation.country.invalid}")
    String country,

    @NotNull(message = "{validation.community.place.required}")
    @DecimalMin(value = "-90", message = "{validation.lat.invalid}")
    @DecimalMax(value = "90", message = "{validation.lat.invalid}")
    Double latitude,

    @NotNull(message = "{validation.community.place.required}")
    @DecimalMin(value = "-180", message = "{validation.lng.invalid}")
    @DecimalMax(value = "180", message = "{validation.lng.invalid}")
    Double longitude
) {
}
