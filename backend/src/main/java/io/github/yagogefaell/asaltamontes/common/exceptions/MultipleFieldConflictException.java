package io.github.yagogefaell.asaltamontes.common.exceptions;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

import io.github.yagogefaell.asaltamontes.common.i18n.MessageKey;

@ResponseStatus(HttpStatus.CONFLICT)
public class MultipleFieldConflictException extends ConflictException {

    private final Map<String, String> errors;
    /** T131c: the same errors by key, so the answer goes in the language of the request; null for plain texts. */
    private final transient Map<String, MessageKey> keys;

    public MultipleFieldConflictException(Map<String, String> errors) {
        super("Multiple field conflicts");
        this.errors = errors;
        this.keys = null;
    }

    private MultipleFieldConflictException(Map<String, MessageKey> keys, boolean byKey) {
        super("Multiple field conflicts");
        Map<String, String> spanish = new LinkedHashMap<>();
        keys.forEach((field, key) -> spanish.put(field, key.spanish()));
        this.errors = spanish;
        this.keys = Collections.unmodifiableMap(new LinkedHashMap<>(keys));
    }

    /** Field → text by key. */
    public static MultipleFieldConflictException of(Map<String, MessageKey> keys) {
        return new MultipleFieldConflictException(keys, true);
    }

    public static MultipleFieldConflictException of(String field, MessageKey key) {
        return of(Map.of(field, key));
    }

    /** In Spanish. */
    public Map<String, String> getErrors() {
        return errors;
    }

    public Map<String, MessageKey> getErrorKeys() {
        return keys;
    }
}
