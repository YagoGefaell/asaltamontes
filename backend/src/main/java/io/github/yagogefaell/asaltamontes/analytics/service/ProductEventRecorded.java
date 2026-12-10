package io.github.yagogefaell.asaltamontes.analytics.service;

import java.util.HashMap;
import java.util.Map;

import io.github.yagogefaell.asaltamontes.analytics.domain.ProductEventName;

/**
 * Something worth measuring happened (T69a, D-001): any domain publishes it with {@code ApplicationEventPublisher} and
 * {@link ProductEventWriter} stores it once the operation has committed. Internal ids: it never leaves the backend.
 * {@code userId} null: anonymous (no session, or on purpose, as in {@code reporte_creado}). The props go through the
 * whitelist of the name before being written. {@code dedupeKey}: the same key is written once per {@link
 * ProductEventWriter#DEDUPE_WINDOW} (a reload or a repeated request is not another view); it lives only in memory and is
 * never stored.
 */
public record ProductEventRecorded(ProductEventName name, Long userId, Long eventId, Long communityId, Map<String, Object> props,
                                   String dedupeKey) {

    public ProductEventRecorded {
        props = props == null ? Map.of() : Map.copyOf(props);
    }

    public ProductEventRecorded(ProductEventName name, Long userId, Long eventId, Long communityId, Map<String, Object> props) {
        this(name, userId, eventId, communityId, props, null);
    }

    /** Props from key/value pairs; a null value leaves the key out. */
    public static Map<String, Object> props(Object... keysAndValues) {
        Map<String, Object> props = new HashMap<>();
        for (int i = 0; i + 1 < keysAndValues.length; i += 2) {
            if (keysAndValues[i + 1] != null) {
                props.put((String) keysAndValues[i], keysAndValues[i + 1]);
            }
        }
        return props;
    }
}
