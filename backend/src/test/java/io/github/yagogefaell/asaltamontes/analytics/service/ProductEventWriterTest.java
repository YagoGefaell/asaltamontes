package io.github.yagogefaell.asaltamontes.analytics.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import com.fasterxml.jackson.databind.ObjectMapper;

import io.github.yagogefaell.asaltamontes.analytics.domain.ProductEventName;
import io.github.yagogefaell.asaltamontes.infrastructure.ratelimit.RateLimiter;

/** T69a: the defences against filling the table or inflating a figure on purpose. */
class ProductEventWriterTest {

    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final ProductEventWriter writer = new ProductEventWriter(jdbc, new ObjectMapper(), new RateLimiter());

    @Test
    void aUser_isCappedPerMinute() throws Exception {
        for (int i = 0; i < ProductEventWriter.MAX_PER_USER_PER_MINUTE + 5; i++) {
            writer.write(new ProductEventRecorded(ProductEventName.ASISTENCIA_CAMBIADA, 7L, (long) i, null, Map.of()));
        }
        verify(jdbc, times(ProductEventWriter.MAX_PER_USER_PER_MINUTE)).update(anyString(), any(Object[].class));
    }

    @Test
    void theAnonymousCap_isPerName_soPublicOpensDoNotUseUpTheReports() throws Exception {
        for (int i = 0; i < ProductEventWriter.MAX_ANONYMOUS_PER_HOUR + 5; i++) {
            writer.write(new ProductEventRecorded(ProductEventName.ENLACE_QUEDADA_ABIERTO, null, 1L, null, Map.of("session", false)));
        }
        writer.write(new ProductEventRecorded(ProductEventName.REPORTE_CREADO, null, null, null, Map.of("target", "EVENT")));
        verify(jdbc, times(ProductEventWriter.MAX_ANONYMOUS_PER_HOUR + 1)).update(anyString(), any(Object[].class));
    }

    @Test
    void theSameDedupeKey_isWrittenOnce() throws Exception {
        writer.write(new ProductEventRecorded(ProductEventName.QUEDADA_VISTA, 8L, 1L, null, Map.of("origin", "HOME"), "view:8:1"));
        writer.write(new ProductEventRecorded(ProductEventName.QUEDADA_VISTA, 8L, 1L, null, Map.of("origin", "MAP"), "view:8:1"));
        writer.write(new ProductEventRecorded(ProductEventName.QUEDADA_VISTA, 8L, 2L, null, Map.of("origin", "MAP"), "view:8:2"));
        verify(jdbc, times(2)).update(anyString(), any(Object[].class));
    }
}
