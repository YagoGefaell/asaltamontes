package io.github.yagogefaell.asaltamontes.common.exceptions;

/** The sign-up token of a new Google user is missing, expired or tampered with (400, {@code code=GOOGLE_SIGNUP_INVALID}), BUG-112. */
public class InvalidGoogleSignupException extends BadRequestException {
    public InvalidGoogleSignupException() {
        super("La sesión de registro con Google ha caducado. Vuelve a pulsar «Continuar con Google»");
    }
}
