package io.github.yagogefaell.asaltamontes.common.exceptions;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * An event cannot be published without what a runner needs to decide whether to go (T57b, Q-4). 422 with the codes of
 * what is missing ({@code missing}, in the order of the form) and a message per field ({@code errors}), so the button
 * can say «Falta: punto en el mapa, terreno» and take her to the first one.
 */
public class IncompleteEventException extends RuntimeException {

    private final Map<String, String> missing;

    public IncompleteEventException(Map<String, String> missing) {
        super("Falta: " + String.join(", ", missing.values()));
        this.missing = new LinkedHashMap<>(missing);
    }

    public List<String> getCodes() {
        return List.copyOf(missing.keySet());
    }

    public Map<String, String> getMessages() {
        return missing;
    }
}
