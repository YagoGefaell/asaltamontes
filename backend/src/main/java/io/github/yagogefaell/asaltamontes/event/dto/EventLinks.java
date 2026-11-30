package io.github.yagogefaell.asaltamontes.event.dto;

/** Links an event can carry (route, race registration): only https, no spaces, so no javascript: or data: URLs. */
final class EventLinks {

    static final String HTTPS = "^https://[^\\s]+$";

    private EventLinks() {
    }
}
