package io.github.yagogefaell.asaltamontes.infrastructure.sentry;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import io.sentry.Breadcrumb;
import io.sentry.Hint;
import io.sentry.JsonSerializer;
import io.sentry.SentryEvent;
import io.sentry.SentryOptions;
import io.sentry.protocol.Message;
import io.sentry.protocol.Request;
import io.sentry.protocol.SentryException;
import io.sentry.protocol.User;

class SentryEventScrubberTest {

    private final SentryEventScrubber scrubber = new SentryEventScrubber();

    private SentryEvent loadedEvent() {
        SentryEvent event = new SentryEvent(new IllegalStateException("user ana@example.com failed"));
        event.setRelease("v1.2.3");
        event.setEnvironment("production");

        Request request = new Request();
        request.setMethod("POST");
        request.setUrl("https://app.example.com/api/users/ana_p?e=1&s=SIGNATURE");
        request.setQueryString("e=1&s=SIGNATURE");
        request.setHeaders(Map.of("Authorization", "Bearer eyJhbGciOi.eyJzdWIiOi.sig", "Cookie", "refresh_token=abc"));
        request.setCookies("refresh_token=abc");
        request.setData("{\"password\":\"Montana-2026\"}");
        event.setRequest(request);

        User user = new User();
        user.setId("42");
        user.setEmail("ana@example.com");
        user.setUsername("ana_p");
        user.setIpAddress("203.0.113.7");
        event.setUser(user);

        event.setExtra("body", "secret");
        event.setTag("who", "ana");
        event.getContexts().put("device", Map.of("name", "ana-phone"));
        event.setBreadcrumbs(List.of(new Breadcrumb("select * from users where email='ana@example.com'")));
        event.setMessage(new Message());
        event.setServerName("host-ana");
        event.setTransaction("GET /api/users/{username}");

        SentryException exception = new SentryException();
        exception.setType("java.lang.IllegalStateException");
        exception.setValue("user ana@example.com failed");
        event.setExceptions(List.of(exception));
        return event;
    }

    @Test
    void leavesNoPersonalDataInTheSerializedEvent() throws Exception {
        SentryEvent clean = scrubber.execute(loadedEvent(), new Hint());

        var out = new java.io.StringWriter();
        new JsonSerializer(new SentryOptions()).serialize(clean, out);
        String json = out.toString();

        assertThat(json)
                .contains("v1.2.3", "production", "java.lang.IllegalStateException", "POST")
                .doesNotContain("ana@example.com", "ana_p", "203.0.113.7", "SIGNATURE", "Bearer", "refresh_token",
                        "Montana-2026", "host-ana", "ana-phone", "\"user\"", "breadcrumbs", "headers", "cookies",
                        "query_string", "\"extra\"", "\"tags\"");
        assertThat(clean.getContexts().isEmpty()).isTrue();
        assertThat(clean.getExceptions().get(0).getValue()).isEqualTo(SentryEventScrubber.REDACTED);
        assertThat(clean.getThrowable()).isNull();
    }

    @Test
    void keepsAnExceptionMessageThatCarriesNothingSensitive() {
        assertThat(SentryEventScrubber.scrubText("Connection refused")).isEqualTo("Connection refused");
        assertThat(SentryEventScrubber.scrubText(null)).isNull();
    }

    @Test
    void redactsMessagesWithEmailsOrTokens() {
        assertThat(SentryEventScrubber.scrubText("no user ana@example.com")).isEqualTo(SentryEventScrubber.REDACTED);
        assertThat(SentryEventScrubber.scrubText("bad jwt eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxIn0.abc"))
                .isEqualTo(SentryEventScrubber.REDACTED);
        assertThat(SentryEventScrubber.scrubText("Authorization: Bearer abc")).isEqualTo(SentryEventScrubber.REDACTED);
        assertThat(SentryEventScrubber.scrubText("token=abc123")).isEqualTo(SentryEventScrubber.REDACTED);
        assertThat(SentryEventScrubber.scrubText("sig 0123456789abcdef0123456789abcdef0123"))
                .isEqualTo(SentryEventScrubber.REDACTED);
    }
}
