package io.github.yagogefaell.asaltamontes.common.exceptions;

import io.github.yagogefaell.asaltamontes.common.i18n.MessageKey;

/** One text whether the user does not exist or the password is wrong (D-012): the answer is no oracle for usernames. */
public class InvalidUsernameOrPasswordException extends LocalizedException {

    public InvalidUsernameOrPasswordException() {
        super(MessageKey.of("auth.login.invalid"));
    }

}
