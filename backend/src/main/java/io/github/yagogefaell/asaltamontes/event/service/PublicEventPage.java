package io.github.yagogefaell.asaltamontes.event.service;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

import io.github.yagogefaell.asaltamontes.event.domain.EventLevel;
import io.github.yagogefaell.asaltamontes.event.dto.PublicEventDto;
import io.github.yagogefaell.asaltamontes.infrastructure.mail.MailProperties;
import lombok.RequiredArgsConstructor;

/**
 * T60a: the HTML of a shared link. WhatsApp and the other previews do not run JavaScript, so the Open Graph tags come
 * written: title, «Sáb 7 de marzo · 9:30 · Vigo · 8 km · Todos los niveles», a brand image (first version: fixed; one
 * drawn from the card is a later PR) and the canonical link. A person who opens it goes on to the event in the app by
 * script to its public page (T60b, /quedada/<id>). Every value is escaped; nothing else of the event is in the page, and it
 * asks not to be indexed.
 */
@Component
@RequiredArgsConstructor
public class PublicEventPage {

    private static final Locale ES = Locale.forLanguageTag("es-ES");
    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("EEE d 'de' MMMM · H:mm", ES);
    private static final Map<EventLevel, String> LEVELS = Map.of(
            EventLevel.BEGINNER, "Principiante", EventLevel.INTERMEDIATE, "Medio",
            EventLevel.ADVANCED, "Avanzado", EventLevel.ALL, "Todos los niveles");

    private final MailProperties app;

    public String of(PublicEventDto event) {
        String base = base();
        String url = base + "/q/" + event.id();
        String title = event.communityName() != null ? event.title() + " · " + event.communityName() : event.title();
        return """
                <!doctype html>
                <html lang="es">
                <head>
                <meta charset="utf-8">
                <meta name="viewport" content="width=device-width, initial-scale=1">
                <meta name="robots" content="noindex">
                <title>%1$s</title>
                <meta property="og:type" content="website">
                <meta property="og:site_name" content="Asaltamontes Female">
                <meta property="og:title" content="%1$s">
                <meta property="og:description" content="%2$s">
                <meta property="og:image" content="%3$s">
                <meta property="og:url" content="%4$s">
                <meta name="twitter:card" content="summary">
                <link rel="canonical" href="%4$s">
                </head>
                <body>
                <p>%1$s</p>
                <p>%2$s</p>
                <p><a href="%5$s">Ver la quedada en Asaltamontes Female</a></p>
                <script>location.replace(%6$s)</script>
                </body>
                </html>
                """.formatted(esc(title), esc(description(event)), esc(base + "/icon-512.png"), esc(url),
                esc("/quedada/" + event.id()), jsString("/quedada/" + event.id()));
    }

    public String notFound() {
        return """
                <!doctype html>
                <html lang="es">
                <head><meta charset="utf-8"><meta name="robots" content="noindex"><title>Asaltamontes Female</title></head>
                <body><p>Esta quedada no está disponible.</p><p><a href="/">Ir a Asaltamontes Female</a></p></body>
                </html>
                """;
    }

    /** «Sáb 7 de marzo · 9:30 · Vigo · 8 km · Todos los niveles»: what is set, in the time of the event. */
    static String description(PublicEventDto event) {
        List<String> parts = new ArrayList<>();
        String when = ZonedDateTime.ofInstant(event.startsAt(), zone(event.timezone())).format(WHEN);
        parts.add(Character.toUpperCase(when.charAt(0)) + when.substring(1));
        if (event.city() != null && !event.city().isBlank()) {
            parts.add(event.city().strip());
        }
        if (event.distanceKm() != null) {
            parts.add(event.distanceKm().stripTrailingZeros().toPlainString().replace('.', ',') + " km");
        }
        if (event.level() != null) {
            parts.add(LEVELS.get(event.level()));
        }
        return String.join(" · ", parts);
    }

    private String base() {
        String url = app.getAppBaseUrl() == null ? "" : app.getAppBaseUrl().strip();
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }

    private static ZoneId zone(String timezone) {
        try {
            return ZoneId.of(timezone);
        } catch (RuntimeException e) {
            return ZoneId.of("Europe/Madrid");
        }
    }

    private static String esc(String value) {
        return HtmlUtils.htmlEscape(value, "UTF-8");
    }

    /** A JavaScript string literal for an inline script: only [0-9a-f/-] reach here (a UUID path), quoted to be safe. */
    private static String jsString(String value) {
        return "\"" + value.replaceAll("[^0-9A-Za-z/_-]", "") + "\"";
    }
}
