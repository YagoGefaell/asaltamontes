package io.github.yagogefaell.asaltamontes.admin.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** T66: the community absorbed by the one in the path and, optionally, the name the kept one takes (the seal stays). */
public record AdminMergeCommunitiesDto(
        @NotBlank(message = "Indica la comunidad que se fusiona")
        String fromSlug,
        @Size(max = 100, message = "El nombre de la comunidad no puede superar los 100 caracteres")
        String newName) {}
