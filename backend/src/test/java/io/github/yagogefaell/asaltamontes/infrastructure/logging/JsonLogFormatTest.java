package io.github.yagogefaell.asaltamontes.infrastructure.logging;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.spi.LoggingEvent;
import net.logstash.logback.encoder.LogstashEncoder;

/** Prod logs (logback-spring.xml, profile prod) are one JSON object per line, with the MDC requestId. */
class JsonLogFormatTest {

    @Test
    void logLine_isValidJsonWithRequestId() throws Exception {
        LoggerContext context = new LoggerContext();
        LogstashEncoder encoder = new LogstashEncoder();
        encoder.setContext(context);
        encoder.start();

        LoggingEvent event = new LoggingEvent("x", context.getLogger("test"), Level.INFO, "Something happened", null, null);
        event.setMDCPropertyMap(Map.of(RequestIdFilter.MDC_KEY, "abc-123"));

        String line = new String(encoder.encode(event), StandardCharsets.UTF_8);
        JsonNode json = new ObjectMapper().readTree(line);

        assertThat(line.strip().lines().count()).isEqualTo(1);
        assertThat(json.get("message").asText()).isEqualTo("Something happened");
        assertThat(json.get(RequestIdFilter.MDC_KEY).asText()).isEqualTo("abc-123");
    }

    @Test
    void prodProfile_usesTheJsonEncoderAndOtherProfilesDoNot() throws Exception {
        try (var in = getClass().getResourceAsStream("/logback-spring.xml")) {
            String xml = new String(in.readAllBytes(), StandardCharsets.UTF_8);

            assertThat(xml).contains("<springProfile name=\"prod\">").contains("LogstashEncoder");
            assertThat(xml).contains("<springProfile name=\"!prod\">");
        }
    }
}
