package io.github.yagogefaell.asaltamontes.infrastructure.sentry;

import java.util.List;
import java.util.regex.Pattern;

import io.sentry.Hint;
import io.sentry.SentryEvent;
import io.sentry.SentryOptions;
import io.sentry.protocol.Request;
import io.sentry.protocol.SentryException;

/**
 * Last filter before an error leaves the server (T27b, D-043). Sentry is a third party: only technical data of the
 * error (type, stack, release, environment) may go out. Everything that can identify a person or carry her content is
 * removed: request (headers, cookies, body, query, URL), user, extras, contexts, tags, breadcrumbs, and the text of
 * an exception that contains an email or something that looks like a token.
 *
 * <p>The user is dropped entirely: users have no {@code public_id} yet (D-021 addresses them by username, which
 * identifies her), so there is no identifier that is safe to send.
 */
public class SentryEventScrubber implements SentryOptions.BeforeSendCallback {

    static final String REDACTED = "[redacted]";

    private static final Pattern EMAIL = Pattern.compile("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}");
    /** JWT (three base64url parts) or an "Authorization" style value. */
    private static final Pattern JWT = Pattern.compile("eyJ[A-Za-z0-9_-]{5,}\\.[A-Za-z0-9_-]{5,}\\.[A-Za-z0-9_-]*");
    private static final Pattern AUTH_VALUE = Pattern.compile("(?i)\\b(bearer|basic)\\s+\\S+");
    /** key=value / key: value where the key names a secret. */
    private static final Pattern SECRET_PAIR = Pattern.compile(
            "(?i)(token|secret|password|passwd|authorization|cookie|api[_-]?key)\\s*[=:]\\s*\\S+");
    /** Long opaque runs: signed URL signatures, refresh tokens, hex or base64 secrets. */
    private static final Pattern OPAQUE = Pattern.compile("[A-Za-z0-9_\\-+/=]{32,}");

    @Override
    public SentryEvent execute(SentryEvent event, Hint hint) {
        Request request = event.getRequest();
        if (request != null) {
            // Only the method survives: the URL may carry a username, a slug or a signed-URL query.
            Request clean = new Request();
            clean.setMethod(request.getMethod());
            event.setRequest(clean);
        }
        event.setUser(null);
        event.setExtras(null);
        event.setTags(null);
        event.setBreadcrumbs(null);
        event.setServerName(null);
        if (event.getContexts() != null) {
            event.getContexts().clear();
        }
        event.setMessage(null);
        event.setTransaction(null);

        List<SentryException> exceptions = event.getExceptions();
        if (exceptions != null) {
            for (SentryException exception : exceptions) {
                exception.setValue(scrubText(exception.getValue()));
            }
        }
        // The throwable still holds the original message; the serialized event is built from `exceptions`
        event.setThrowable(null);
        return event;
    }

    /** The text unchanged, or {@link #REDACTED} if it contains an email or something that looks like a secret. */
    static String scrubText(String text) {
        if (text == null || text.isEmpty()) {
            return text;
        }
        if (EMAIL.matcher(text).find() || JWT.matcher(text).find() || AUTH_VALUE.matcher(text).find()
                || SECRET_PAIR.matcher(text).find() || OPAQUE.matcher(text).find()) {
            return REDACTED;
        }
        return text;
    }
}
