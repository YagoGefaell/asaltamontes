package io.github.yagogefaell.asaltamontes.common.exceptions;

import org.springframework.http.HttpStatus;

import io.github.yagogefaell.asaltamontes.common.i18n.MessageKey;

public class InvalidTokenException extends LocalizedException {
    private final HttpStatus status;

    public InvalidTokenException(String message) {
        super(message);
        this.status = HttpStatus.UNAUTHORIZED;
    }

    public InvalidTokenException(MessageKey key) {
        super(key);
        this.status = HttpStatus.UNAUTHORIZED;
    }

    public HttpStatus getStatus() {
        return status;
    }
}
