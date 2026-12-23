package io.github.yagogefaell.asaltamontes.common.exceptions;

import io.github.yagogefaell.asaltamontes.common.i18n.MessageKey;

/** The request body is bigger than allowed (413); mapped in {@link GlobalExceptionHandler}. */
public class PayloadTooLargeException extends LocalizedException {
    public PayloadTooLargeException(String message) {
        super(message);
    }

    public PayloadTooLargeException(MessageKey key) {
        super(key);
    }
}
