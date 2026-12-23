package io.github.yagogefaell.asaltamontes.user.domain;

import java.util.Set;

/**
 * Interface languages (T131, D-084), the same list as {@code LANGUAGES} in {@code frontend/src/i18n/index.js}. Spanish is
 * the default and the reference.
 */
public final class SupportedLocales {

    public static final String DEFAULT = "es";
    public static final Set<String> ALL = Set.of("es", "en");

    private SupportedLocales() {}

    public static boolean isSupported(String locale) {
        return locale != null && ALL.contains(locale);
    }
}
