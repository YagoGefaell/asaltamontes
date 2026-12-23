package io.github.yagogefaell.asaltamontes.common.i18n;

import java.util.Locale;

import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.web.servlet.i18n.AcceptHeaderLocaleResolver;

import io.github.yagogefaell.asaltamontes.user.domain.SupportedLocales;
import jakarta.servlet.http.HttpServletRequest;

/**
 * The server's texts for the user in her language (T131c, D-084): {@code messages.properties} is Spanish, the default
 * and the reference; {@code messages_<lang>.properties} the others. A request goes by its {@code Accept-Language} (the
 * app sends the language of the interface); a push or an email by the language saved in her account. Anything else,
 * or nothing, is Spanish. Static so exceptions, filters and plain components need no wiring; Spring's own
 * {@code MessageSource} reads the same files for the Bean Validation messages written as {@code {key}}.
 */
public final class ServerMessages {

    public static final Locale DEFAULT = Locale.forLanguageTag(SupportedLocales.DEFAULT);

    private static final ResourceBundleMessageSource SOURCE = new ResourceBundleMessageSource();
    private static final AcceptHeaderLocaleResolver RESOLVER = localeResolver();

    static {
        SOURCE.setBasename("messages");
        SOURCE.setDefaultEncoding("UTF-8");
        // Without this, a missing translation would fall to the JVM's language instead of Spanish
        SOURCE.setFallbackToSystemLocale(false);
    }

    private ServerMessages() {}

    /** Accept-Language against the supported languages; none or an unsupported one is Spanish. */
    public static AcceptHeaderLocaleResolver localeResolver() {
        AcceptHeaderLocaleResolver resolver = new AcceptHeaderLocaleResolver();
        resolver.setSupportedLocales(SupportedLocales.ALL.stream().sorted().map(Locale::forLanguageTag).toList());
        resolver.setDefaultLocale(DEFAULT);
        return resolver;
    }

    public static Locale locale(HttpServletRequest request) {
        return request == null ? DEFAULT : RESOLVER.resolveLocale(request);
    }

    /** The language saved in her account ({@code user_profiles.locale}); null or unknown is Spanish. */
    public static Locale locale(String saved) {
        return SupportedLocales.isSupported(saved) ? Locale.forLanguageTag(saved) : DEFAULT;
    }

    /** A missing key answers with the key itself rather than failing the request; a test keeps the files complete. */
    public static String get(Locale locale, String code, Object... args) {
        return SOURCE.getMessage(code, args == null || args.length == 0 ? null : args, code, locale == null ? DEFAULT : locale);
    }

    public static String get(Locale locale, MessageKey key) {
        return get(locale, key.code(), key.args());
    }

    public static String get(HttpServletRequest request, String code, Object... args) {
        return get(locale(request), code, args);
    }

    public static String spanish(String code, Object... args) {
        return get(DEFAULT, code, args);
    }
}
