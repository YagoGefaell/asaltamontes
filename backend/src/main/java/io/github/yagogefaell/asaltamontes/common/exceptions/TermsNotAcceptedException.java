package io.github.yagogefaell.asaltamontes.common.exceptions;

/** Sign-up without accepting the terms in force (400, {@code code=TERMS_REQUIRED}), T25c. */
public class TermsNotAcceptedException extends BadRequestException {
    public TermsNotAcceptedException() {
        super("Debes aceptar los términos y la política de privacidad vigentes");
    }
}
