package io.github.yagogefaell.asaltamontes.community.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Body of the owner's request. The link is optional and only http(s): it is shown as text, never opened by us. */
public record VerificationRequestInputDto(
    @NotBlank(message = "Cuéntanos por qué tu comunidad debería estar verificada")
    @Size(max = 1000, message = "El motivo no puede superar los 1000 caracteres")
    String reason,

    @Size(max = 300, message = "El enlace no puede superar los 300 caracteres")
    @Pattern(regexp = "^(?i)https?://\\S+$", message = "El enlace debe empezar por http:// o https://")
    String link
) {}
