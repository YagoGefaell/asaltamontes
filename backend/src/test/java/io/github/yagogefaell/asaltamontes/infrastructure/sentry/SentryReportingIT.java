package io.github.yagogefaell.asaltamontes.infrastructure.sentry;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;

import com.fasterxml.jackson.databind.JsonNode;

import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.support.RecordingSentryTransport;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;

/** What reaches Sentry (T27b, D-043), through the real MVC stack and the real wiring, with a fake transport. */
class SentryReportingIT extends AbstractIntegrationTest {

    @Autowired
    private RecordingSentryTransport sentry;

    @Test
    void anUnexpectedErrorIsReportedWithReleaseAndEnvironmentAndWithoutPersonalData() throws Exception {
        UserAccount user = testData.createUser();
        int before = sentry.events().size();

        mockMvc.perform(get("/api/test-support/boom")
                        .param("who", user.getEmail())
                        .queryParam("signature", "s3cr3tSignatureValueThatMustNotLeak")
                        .header(HttpHeaders.COOKIE, "refresh_token=cookie-secret-value")
                        .with(auth.bearer(user)))
                // the response is still the same ProblemDetail of the global handler
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.title").value("Internal Server Error"))
                .andExpect(jsonPath("$.detail").value("Ha ocurrido un error inesperado"));

        assertThat(sentry.events()).hasSize(before + 1);
        String json = sentry.events().get(before);
        JsonNode event = objectMapper.readTree(json);

        assertThat(event.path("release").asText()).isEqualTo("it-1.2.3");
        assertThat(event.path("environment").asText()).isEqualTo("it-test");
        assertThat(event.path("exception").path("values").get(0).path("type").asText())
                .isEqualTo("IllegalStateException");
        // what the person, the request or the exception text could have carried
        assertThat(json)
                .doesNotContain(user.getEmail())
                .doesNotContain(user.getUsername())
                .doesNotContain("Bearer")
                .doesNotContain("cookie-secret-value")
                .doesNotContain("s3cr3tSignatureValueThatMustNotLeak")
                .doesNotContain("token=abc123")
                .doesNotContain("test-support/boom");
        assertThat(event.has("user")).isFalse();
        assertThat(event.path("request").has("headers")).isFalse();
        assertThat(event.path("request").has("cookies")).isFalse();
        assertThat(event.path("request").has("data")).isFalse();
        assertThat(event.path("request").has("query_string")).isFalse();
        assertThat(event.path("request").has("url")).isFalse();
        assertThat(event.has("breadcrumbs")).isFalse();
        assertThat(event.path("exception").path("values").get(0).path("value").asText())
                .isEqualTo(SentryEventScrubber.REDACTED);
    }

    @Test
    void clientErrorsAreNotReported() throws Exception {
        UserAccount user = testData.createUser();
        int before = sentry.events().size();

        mockMvc.perform(get("/api/test-support/not-found").with(auth.bearer(user))).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/test-support/conflict").with(auth.bearer(user))).andExpect(status().isConflict());
        mockMvc.perform(get("/api/test-support/denied").with(auth.bearer(user))).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/test-support/boom").with(auth.bearer(user))).andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/no-such-route").with(auth.bearer(user))).andExpect(status().isNotFound());

        assertThat(sentry.events()).hasSize(before);
    }
}
