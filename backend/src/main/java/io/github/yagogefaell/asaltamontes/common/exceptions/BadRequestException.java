package io.github.yagogefaell.asaltamontes.common.exceptions;

import io.github.yagogefaell.asaltamontes.common.i18n.MessageKey;

/** Invalid request (400). Base class for domain errors of this kind; mapped in {@link GlobalExceptionHandler}. */
public class BadRequestException extends LocalizedException {
    public BadRequestException(String message) {
        super(message);
    }

    public BadRequestException(MessageKey key) {
        super(key);
    }
}
