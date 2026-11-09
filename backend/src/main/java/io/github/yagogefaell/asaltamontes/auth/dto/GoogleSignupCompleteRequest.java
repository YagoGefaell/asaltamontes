package io.github.yagogefaell.asaltamontes.auth.dto;

import static io.github.yagogefaell.asaltamontes.user.validation.UserFieldRules.*;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Last step of signing up with Google (BUG-112): the same fields and rules as {@link RegisterRequest} minus the email
 * and the password. The email comes from the signed token, never from the client.
 */
public record GoogleSignupCompleteRequest(
    @NotBlank(message = "La sesión de registro con Google ha caducado. Vuelve a pulsar «Continuar con Google»")
    @Size(max = 2048, message = "La sesión de registro con Google ha caducado. Vuelve a pulsar «Continuar con Google»")
    String signupToken,

    @NotBlank(message = "Nombre completo requerido")
    @Size(min = FULL_NAME_MIN, max = FULL_NAME_MAX, message = FULL_NAME_SIZE_MESSAGE)
    @Pattern(regexp = FULL_NAME_PATTERN, message = FULL_NAME_PATTERN_MESSAGE)
    String fullName,

    @NotBlank(message = "Username requerido")
    @Size(min = USERNAME_MIN, max = USERNAME_MAX, message = USERNAME_SIZE_MESSAGE)
    @Pattern(regexp = USERNAME_PATTERN, message = USERNAME_PATTERN_MESSAGE)
    String username,

    /** Required when registration is INVITE_ONLY; the check and its neutral error live in InviteService. */
    @Size(max = 64, message = "Código no válido o caducado")
    String inviteCode,

    /** Version of the terms she ticked; must be the one in force (checked in LegalService). */
    @Size(max = 32, message = "Versión de los términos no válida")
    String acceptedTermsVersion
) {
}
