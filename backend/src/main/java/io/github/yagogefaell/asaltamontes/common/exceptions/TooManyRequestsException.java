package io.github.yagogefaell.asaltamontes.common.exceptions;

import io.github.yagogefaell.asaltamontes.common.i18n.MessageKey;

/** A rate limit or capacity limit was hit (429, with {@code Retry-After}); mapped in {@link GlobalExceptionHandler}. */
public class TooManyRequestsException extends LocalizedException {

    private final long retryAfterSeconds;

    public TooManyRequestsException(String message, long retryAfterSeconds) {
        super(message);
        this.retryAfterSeconds = retryAfterSeconds;
    }

    public TooManyRequestsException(MessageKey key, long retryAfterSeconds) {
        super(key);
        this.retryAfterSeconds = retryAfterSeconds;
    }

    public long getRetryAfterSeconds() {
        return retryAfterSeconds;
    }
}
