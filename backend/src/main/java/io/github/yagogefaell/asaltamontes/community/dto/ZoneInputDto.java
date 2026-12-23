package io.github.yagogefaell.asaltamontes.community.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** A zone created or edited from the panel (T82); every field is sent, also when editing. */
public record ZoneInputDto(
    @NotBlank(message = "{validation.zone.name.required}")
    @Size(max = 80, message = "{validation.name.size80}")
    String name,

    @NotNull(message = "{validation.latitude.required}")
    @DecimalMin(value = "-90", message = "{validation.lat.invalid}")
    @DecimalMax(value = "90", message = "{validation.lat.invalid}")
    Double centerLat,

    @NotNull(message = "{validation.longitude.required}")
    @DecimalMin(value = "-180", message = "{validation.lng.invalid}")
    @DecimalMax(value = "180", message = "{validation.lng.invalid}")
    Double centerLng,

    @NotNull(message = "{validation.zone.radius.required}")
    @DecimalMin(value = "0.1", message = "{validation.zone.radius.range}")
    @DecimalMax(value = "500", message = "{validation.zone.radius.range}")
    Double radiusKm,

    @NotBlank(message = "{validation.country.required}")
    @Pattern(regexp = "^[A-Za-z]{2}$", message = "{validation.country.pattern}")
    String country,

    // Absent = active
    Boolean active
) {
}
