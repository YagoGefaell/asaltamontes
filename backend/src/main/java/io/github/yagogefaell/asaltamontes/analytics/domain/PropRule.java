package io.github.yagogefaell.asaltamontes.analytics.domain;

import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * What one key of the {@code props} of a product event may hold (T69a): a value of a closed list, several of them, or a
 * boolean. Nothing else (no numbers, no free text), so nothing personal can slip into the table.
 */
public record PropRule(Kind kind, Set<String> values) {

    public enum Kind { ONE_OF, SOME_OF, BOOLEAN }

    public static final PropRule BOOLEAN = new PropRule(Kind.BOOLEAN, Set.of());

    public static PropRule oneOf(String... values) {
        return new PropRule(Kind.ONE_OF, Set.of(values));
    }

    public static PropRule oneOf(Enum<?>[] values) {
        return oneOf(names(values));
    }

    public static PropRule someOf(String... values) {
        return new PropRule(Kind.SOME_OF, Set.of(values));
    }

    /** The value as it is stored, or null when it does not fit the rule (and the key is left out). */
    public Object accept(Object raw) {
        return switch (kind) {
            case BOOLEAN -> raw instanceof Boolean flag ? flag : null;
            case ONE_OF -> {
                String value = raw instanceof Enum<?> constant ? constant.name() : raw instanceof String text ? text : null;
                yield value != null && values.contains(value) ? value : null;
            }
            case SOME_OF -> {
                if (!(raw instanceof Collection<?> items)) {
                    yield null;
                }
                // Sorted and without repeats: the same set is always written the same way
                TreeSet<String> accepted = new TreeSet<>();
                for (Object item : items) {
                    if (item instanceof String text && values.contains(text)) {
                        accepted.add(text);
                    }
                }
                yield List.copyOf(accepted);
            }
        };
    }

    private static String[] names(Enum<?>[] values) {
        return Arrays.stream(values).map(Enum::name).toArray(String[]::new);
    }
}
