package io.github.yagogefaell.asaltamontes.analytics.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import io.github.yagogefaell.asaltamontes.event.domain.EventType;

/** T69a: the whitelist of props per product event, and the origin that never keeps the text it came with. */
class ProductEventNameTest {

    @Test
    void sanitize_keepsOnlyTheKeysOfTheEvent_withValuesOfItsList() {
        Map<String, Object> raw = new HashMap<>();
        raw.put("organizer", "COMMUNITY");
        raw.put("type", EventType.RACE);
        raw.put("filled", List.of("route", "pace", "route", "ana@mail.com"));
        raw.put("origin", "HOME");
        raw.put("ip", "203.0.113.7");

        assertThat(ProductEventName.QUEDADA_PUBLICADA.sanitize(raw))
                .containsExactly(Map.entry("filled", List.of("pace", "route")), Map.entry("organizer", "COMMUNITY"),
                        Map.entry("type", "RACE"));
    }

    @Test
    void sanitize_dropsFreeText_wrongTypes_andNulls() {
        Map<String, Object> raw = new HashMap<>();
        raw.put("session", "true");
        assertThat(ProductEventName.ENLACE_QUEDADA_ABIERTO.sanitize(raw)).isEmpty();
        assertThat(ProductEventName.ENLACE_QUEDADA_ABIERTO.sanitize(Map.of("session", true))).containsEntry("session", true);
        assertThat(ProductEventName.QUEDADA_VISTA.sanitize(Map.of("origin", "Inicio"))).isEmpty();
        assertThat(ProductEventName.REGISTRO_DESDE_ENLACE.sanitize(Map.of("origin", "LINK"))).isEmpty();
        assertThat(ProductEventName.REPORTE_CREADO.sanitize(null)).isEmpty();
    }

    @Test
    void theNames_areTheOnesOfTheBrief() {
        assertThat(ProductEventName.values()).extracting(ProductEventName::value).containsExactly("quedada_publicada",
                "quedada_vista", "asistencia_cambiada", "enlace_quedada_compartido", "enlace_quedada_abierto",
                "registro_desde_enlace", "comunidad_unida", "reporte_creado");
    }

    @Test
    void origin_isNullWhenAbsent_andOtherWhenUnknown() {
        assertThat(EventOrigin.parse(null)).isNull();
        assertThat(EventOrigin.parse(" map ")).isEqualTo(EventOrigin.MAP);
        assertThat(EventOrigin.parse("")).isEqualTo(EventOrigin.OTHER);
        assertThat(EventOrigin.parse("https://evil.example/?u=ana")).isEqualTo(EventOrigin.OTHER);
        assertThat(ShareChannel.parse("telegram")).isNull();
        assertThat(ShareChannel.parse("whatsapp")).isEqualTo(ShareChannel.WHATSAPP);
    }
}
