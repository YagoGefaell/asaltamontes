package io.github.yagogefaell.asaltamontes.analytics.domain;

import java.util.Locale;

/**
 * Where she came from to an event (T69a, brief §9): the surface of the app that sent her to it. The frontend sends it as
 * the {@code origin} parameter of the requests it already makes (open the event, join it). A closed list: anything else
 * is {@link #OTHER}, never stored as it came.
 */
public enum EventOrigin {
    HOME,
    /** The «Quedadas» tab (calendar list). */
    EVENTS,
    MAP,
    FEED,
    NOTIFICATION,
    /** A shared link (/q/...). */
    LINK,
    COMMUNITY,
    PROFILE,
    SEARCH,
    /** Present but none of the above: a direct URL, a reload, an old client. */
    OTHER;

    /** Null when absent; {@link #OTHER} when present but unknown. Never fails: a bad value must not break the request. */
    public static EventOrigin parse(String raw) {
        if (raw == null) {
            return null;
        }
        try {
            return valueOf(raw.strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return OTHER;
        }
    }
}
