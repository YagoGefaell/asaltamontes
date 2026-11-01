package io.github.yagogefaell.asaltamontes.auth.dto;

import static io.github.yagogefaell.asaltamontes.user.validation.UserFieldRules.*;

import jakarta.validation.constraints.Size;

/**
 * Confirmation of an account deletion: the current password, or for accounts that only have Google (no password) a
 * fresh Google authorization code obtained just now with {@code prompt=login} (recent re-authentication).
 */
public record DeleteAccountRequest(
    @Size(max = PASSWORD_MAX, message = PASSWORD_SIZE_MESSAGE)
    String password,

    @Size(max = 2048, message = "Código de Google demasiado largo")
    String googleCode
) {}
