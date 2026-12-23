package io.github.yagogefaell.asaltamontes.common.exceptions;

import io.github.yagogefaell.asaltamontes.common.i18n.MessageKey;

/** Request conflicts with the current state (409). Base class for domain errors of this kind; mapped in {@link GlobalExceptionHandler}. */
public class ConflictException extends LocalizedException {
    public ConflictException(String message) {
        super(message);
    }

    public ConflictException(MessageKey key) {
        super(key);
    }
}
