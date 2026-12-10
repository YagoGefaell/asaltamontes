package io.github.yagogefaell.asaltamontes.analytics.domain;

import java.util.Map;
import java.util.TreeMap;

import io.github.yagogefaell.asaltamontes.event.domain.AttendeeStatus;
import io.github.yagogefaell.asaltamontes.event.domain.EventType;
import io.github.yagogefaell.asaltamontes.report.domain.ReportReason;
import io.github.yagogefaell.asaltamontes.report.domain.ReportTargetType;

/**
 * The product events of Phase 1 (T69a, brief §9) and the whitelist of the {@code props} of each one. A key that is not in
 * its list, or a value that does not fit its rule, is left out before writing. The name is stored as in the brief.
 */
public enum ProductEventName {

    /** An event went public (created published or a draft published): who signs it, its type and the optional fields filled. */
    QUEDADA_PUBLICADA("quedada_publicada", Map.of(
            "organizer", PropRule.oneOf("USER", "COMMUNITY"),
            "type", PropRule.oneOf(EventType.values()),
            "filled", PropRule.someOf(PublishedFields.ALL))),
    /** She opened an event, and from where. */
    QUEDADA_VISTA("quedada_vista", Map.of(
            "origin", PropRule.oneOf(EventOrigin.values()))),
    /** She joined, waits, said «Puede que sí» or left, and from where. */
    ASISTENCIA_CAMBIADA("asistencia_cambiada", Map.of(
            "status", PropRule.oneOf(AttendeeStatus.values()),
            "origin", PropRule.oneOf(EventOrigin.values()))),
    ENLACE_QUEDADA_COMPARTIDO("enlace_quedada_compartido", Map.of(
            "channel", PropRule.oneOf(ShareChannel.values()))),
    /** A shared link was opened, with or without a session. */
    ENLACE_QUEDADA_ABIERTO("enlace_quedada_abierto", Map.of(
            "session", PropRule.BOOLEAN)),
    /** Written by the sign-up from a link (T60c), which does not exist yet. */
    REGISTRO_DESDE_ENLACE("registro_desde_enlace", Map.of()),
    /** She became a member: straight away, or her request was approved. */
    COMUNIDAD_UNIDA("comunidad_unida", Map.of(
            "via", PropRule.oneOf("DIRECT", "REQUEST"))),
    /** Without who reported nor what: only the kind of thing and the reason. */
    REPORTE_CREADO("reporte_creado", Map.of(
            "target", PropRule.oneOf(ReportTargetType.values()),
            "reason", PropRule.oneOf(ReportReason.values())));

    private final String value;
    private final Map<String, PropRule> props;

    ProductEventName(String value, Map<String, PropRule> props) {
        this.value = value;
        this.props = props;
    }

    /** The name as it is stored. */
    public String value() {
        return value;
    }

    /** Only the allowed keys with values that fit, in a stable order. */
    public Map<String, Object> sanitize(Map<String, ?> raw) {
        Map<String, Object> clean = new TreeMap<>();
        if (raw == null) {
            return clean;
        }
        raw.forEach((key, given) -> {
            PropRule rule = props.get(key);
            Object accepted = rule == null || given == null ? null : rule.accept(given);
            if (accepted != null) {
                clean.put(key, accepted);
            }
        });
        return clean;
    }

    /** The optional fields of an event that {@code quedada_publicada} says were filled. */
    public static final class PublishedFields {
        public static final String DESCRIPTION = "description";
        public static final String ELEVATION = "elevation";
        public static final String CAPACITY = "capacity";
        public static final String PACE = "pace";
        public static final String NO_ONE_LEFT_BEHIND = "noOneLeftBehind";
        public static final String DURATION = "duration";
        public static final String ROUTE = "route";
        public static final String REGISTRATION_LINK = "registrationLink";
        static final String[] ALL = {DESCRIPTION, ELEVATION, CAPACITY, PACE, NO_ONE_LEFT_BEHIND, DURATION, ROUTE,
                REGISTRATION_LINK};

        private PublishedFields() {}
    }
}
