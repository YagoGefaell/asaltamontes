package io.github.yagogefaell.asaltamontes.analytics.domain;

import java.util.Locale;

/** How the link of an event was shared (T69a): the share sheet of the phone, copied, or «Compartir por WhatsApp». */
public enum ShareChannel {
    NATIVE,
    COPY,
    WHATSAPP;

    /** Null when absent or unknown: the share is still counted, without its channel. */
    public static ShareChannel parse(String raw) {
        if (raw == null) {
            return null;
        }
        try {
            return valueOf(raw.strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
