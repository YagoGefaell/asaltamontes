package io.github.yagogefaell.asaltamontes.support;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.springframework.boot.test.context.TestComponent;

import io.sentry.Hint;
import io.sentry.ITransportFactory;
import io.sentry.RequestDetails;
import io.sentry.SentryEnvelope;
import io.sentry.SentryEnvelopeItem;
import io.sentry.SentryItemType;
import io.sentry.SentryOptions;
import io.sentry.transport.ITransport;
import io.sentry.transport.RateLimiter;

/**
 * Fake Sentry transport for integration tests (T27b): nothing leaves the JVM, and the tests read what WOULD have been
 * sent, as the JSON of each event. The test profile gives the shared context a dummy DSN so the real wiring runs.
 */
@TestComponent
public class RecordingSentryTransport implements ITransportFactory {

    // static: Sentry is a JVM-wide singleton and the last Spring context to start owns it, so every instance must share the list
    private static final List<String> events = new CopyOnWriteArrayList<>();

    @Override
    public ITransport create(SentryOptions options, RequestDetails requestDetails) {
        return new ITransport() {
            @Override
            public void send(SentryEnvelope envelope, Hint hint) throws IOException {
                for (SentryEnvelopeItem item : envelope.getItems()) {
                    if (item.getHeader().getType() == SentryItemType.Event) {
                        try {
                            events.add(new String(item.getData(), StandardCharsets.UTF_8));
                        } catch (Exception e) {
                            throw new IOException(e);
                        }
                    }
                }
            }

            @Override
            public void flush(long timeoutMillis) {
            }

            @Override
            public RateLimiter getRateLimiter() {
                return null;
            }

            @Override
            public void close() {
            }

            @Override
            public void close(boolean isRestarting) {
            }
        };
    }

    /** JSON of every error event captured so far. */
    public List<String> events() {
        return events;
    }
}
