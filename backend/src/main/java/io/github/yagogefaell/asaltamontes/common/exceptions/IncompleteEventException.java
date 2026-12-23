package io.github.yagogefaell.asaltamontes.common.exceptions;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import io.github.yagogefaell.asaltamontes.common.i18n.ServerMessages;

/**
 * An event cannot be published without what a runner needs to decide whether to go (T57b, Q-4). 422 with the codes of
 * what is missing ({@code missing}, in the order of the form) and a message per field ({@code errors}), so the button
 * can say «Falta: punto en el mapa, terreno» and take her to the first one. The texts go by key (T131c), in the language
 * of the request; {@link #getMessage()} stays in Spanish.
 */
public class IncompleteEventException extends RuntimeException {

    /** Code → key of what the button says is missing. */
    private final Map<String, String> missing;

    public IncompleteEventException(Map<String, String> missing) {
        super(message(missing, ServerMessages.DEFAULT));
        this.missing = new LinkedHashMap<>(missing);
    }

    public List<String> getCodes() {
        return List.copyOf(missing.keySet());
    }

    /** In Spanish. */
    public Map<String, String> getMessages() {
        return getMessages(ServerMessages.DEFAULT);
    }

    public Map<String, String> getMessages(Locale locale) {
        Map<String, String> texts = new LinkedHashMap<>();
        missing.forEach((code, key) -> texts.put(code, ServerMessages.get(locale, key)));
        return texts;
    }

    public String getMessage(Locale locale) {
        return message(missing, locale);
    }

    private static String message(Map<String, String> missing, Locale locale) {
        List<String> texts = missing.values().stream().map(key -> ServerMessages.get(locale, key)).toList();
        return ServerMessages.get(locale, "event.missing", String.join(", ", texts));
    }
}
