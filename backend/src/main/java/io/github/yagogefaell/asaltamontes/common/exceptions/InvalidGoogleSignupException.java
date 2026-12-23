package io.github.yagogefaell.asaltamontes.common.exceptions;

import io.github.yagogefaell.asaltamontes.common.i18n.MessageKey;

/** The sign-up token of a new Google user is missing, expired or tampered with (400, {@code code=GOOGLE_SIGNUP_INVALID}), BUG-112. */
public class InvalidGoogleSignupException extends BadRequestException {
    public InvalidGoogleSignupException() {
        super(MessageKey.of("auth.google.signupExpired"));
    }
}
