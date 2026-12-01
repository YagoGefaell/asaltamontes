package io.github.yagogefaell.asaltamontes.user.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Her zone (T59a, D-052.12): a city and its centre, for «Próximas cerca de ti». Never her real position: the backend
 * keeps 2 decimals (~1 km) whatever it receives. Private: it only appears in her own GET /api/users/me and her export.
 */
public record HomeZoneDto(
    @NotBlank(message = "La ciudad es obligatoria")
    @Size(min = 2, max = 50, message = "La ciudad debe tener entre 2 y 50 caracteres")
    String city,

    @NotNull(message = "La latitud es obligatoria")
    @DecimalMin(value = "-90", message = "La latitud no es válida")
    @DecimalMax(value = "90", message = "La latitud no es válida")
    BigDecimal latitude,

    @NotNull(message = "La longitud es obligatoria")
    @DecimalMin(value = "-180", message = "La longitud no es válida")
    @DecimalMax(value = "180", message = "La longitud no es válida")
    BigDecimal longitude
) {}
