package io.github.yagogefaell.asaltamontes.common.exceptions;

import io.github.yagogefaell.asaltamontes.common.i18n.MessageKey;

/** The action needs a verified email (403 with {@code code=EMAIL_NOT_VERIFIED}, so the front can show the banner). */
public class EmailNotVerifiedException extends ForbiddenException {
    public EmailNotVerifiedException() {
        super(MessageKey.of("auth.email.notVerified"));
    }
}
