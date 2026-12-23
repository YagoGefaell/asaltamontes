package io.github.yagogefaell.asaltamontes.common.exceptions;

import io.github.yagogefaell.asaltamontes.common.i18n.MessageKey;

/** Sign-up without accepting the terms in force (400, {@code code=TERMS_REQUIRED}), T25c. */
public class TermsNotAcceptedException extends BadRequestException {
    public TermsNotAcceptedException() {
        super(MessageKey.of("auth.terms.required"));
    }
}
