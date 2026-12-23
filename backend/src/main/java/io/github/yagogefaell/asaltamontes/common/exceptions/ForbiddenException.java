package io.github.yagogefaell.asaltamontes.common.exceptions;

import io.github.yagogefaell.asaltamontes.common.i18n.MessageKey;

/** The user is authenticated but not allowed to do this (403). Mapped in {@link GlobalExceptionHandler}. */
public class ForbiddenException extends LocalizedException {
    public ForbiddenException(String message) {
        super(message);
    }

    public ForbiddenException(MessageKey key) {
        super(key);
    }
}
