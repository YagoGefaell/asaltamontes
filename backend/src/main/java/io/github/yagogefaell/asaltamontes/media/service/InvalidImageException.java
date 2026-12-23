package io.github.yagogefaell.asaltamontes.media.service;

import io.github.yagogefaell.asaltamontes.common.exceptions.BadRequestException;
import io.github.yagogefaell.asaltamontes.common.i18n.MessageKey;

/** The uploaded file is not an acceptable image (wrong type, corrupt, too small or too big). The message is shown to the user. */
public class InvalidImageException extends BadRequestException {
    public InvalidImageException(String message) {
        super(message);
    }

    public InvalidImageException(MessageKey key) {
        super(key);
    }
}
