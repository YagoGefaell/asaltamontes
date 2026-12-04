package io.github.yagogefaell.asaltamontes.admin.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** T75: the new name of a community, set by the administration (the seal stays). */
public record AdminRenameCommunityDto(
        @NotBlank(message = "El nombre de la comunidad es obligatorio")
        @Size(max = 100, message = "El nombre de la comunidad no puede superar los 100 caracteres")
        String name) {}
