package io.github.yagogefaell.asaltamontes.common.i18n;

/**
 * A text for the user by its key in {@code messages*.properties} (T131c, D-084), resolved in her language when the answer
 * is written. {@code args} fill {@code {0}}, {@code {1}}… ({@link java.text.MessageFormat}: a quote is written {@code ''}).
 */
public record MessageKey(String code, Object... args) {

    public static MessageKey of(String code, Object... args) {
        return new MessageKey(code, args);
    }

    /** The text in Spanish, the reference language: what logs and {@code getMessage()} show. */
    public String spanish() {
        return ServerMessages.spanish(code, args);
    }
}
