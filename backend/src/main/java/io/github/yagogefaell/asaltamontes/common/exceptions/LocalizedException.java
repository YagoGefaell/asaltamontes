package io.github.yagogefaell.asaltamontes.common.exceptions;

import io.github.yagogefaell.asaltamontes.common.i18n.MessageKey;

/**
 * A domain error whose text may come by key (T131c): {@link GlobalExceptionHandler} writes it in the language of the
 * request, while {@link #getMessage()} stays in Spanish for logs and tests. Errors still built from a plain text (the
 * domains not yet moved to keys) answer that text in every language.
 */
public abstract class LocalizedException extends RuntimeException {

    private final transient MessageKey messageKey;

    protected LocalizedException(String message) {
        super(message);
        this.messageKey = null;
    }

    protected LocalizedException(MessageKey key) {
        super(key.spanish());
        this.messageKey = key;
    }

    /** Null when the error carries a plain text. */
    public MessageKey getMessageKey() {
        return messageKey;
    }
}
