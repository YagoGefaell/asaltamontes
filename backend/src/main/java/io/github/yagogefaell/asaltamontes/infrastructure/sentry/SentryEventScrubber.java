package io.github.yagogefaell.asaltamontes.infrastructure.sentry;

import java.util.List;

import io.sentry.Hint;
import io.sentry.SentryEvent;
import io.sentry.SentryOptions;
import io.sentry.protocol.Request;
import io.sentry.protocol.SentryException;

/**
 * Last filter before an error leaves the server (T27b, D-043). Sentry is a third party: only technical data of the
 * error (type, stack, release, environment) may go out. Everything that can identify a person or carry her content is
 * removed: request (headers, cookies, body, query, URL), user, extras, contexts, tags, breadcrumbs, and the message
 * of every exception (it may quote a username, an email or a token; the type and the stack are enough to triage).
 *
 * <p>The user is dropped entirely: users have no {@code public_id} yet (D-021 addresses them by username, which
 * identifies her), so there is no identifier that is safe to send.
 */
public class SentryEventScrubber implements SentryOptions.BeforeSendCallback {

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
                // Never the text: it can quote a username (PostgreSQL "Key (username)=(x)"), an email or a token. Type + stack suffice
                exception.setValue(null);
            }
        }
        // The throwable still holds the original message; the serialized event is built from `exceptions`
        event.setThrowable(null);
        return event;
    }
}
