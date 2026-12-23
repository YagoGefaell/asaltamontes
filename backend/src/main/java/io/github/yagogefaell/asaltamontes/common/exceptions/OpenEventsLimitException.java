package io.github.yagogefaell.asaltamontes.common.exceptions;

import io.github.yagogefaell.asaltamontes.common.i18n.MessageKey;

/**
 * She already has the most published events that are still to come (T78, D-062). 409 with the code
 * {@code OPEN_EVENTS_LIMIT}; the event can still be kept as a draft. A captain publishing someone else's draft is told it is
 * its organizer's limit, not hers.
 */
public class OpenEventsLimitException extends ConflictException {

    public OpenEventsLimitException(int limit, boolean own) {
        super(MessageKey.of(own ? "event.openLimit.own" : "event.openLimit.organizer", limit));
    }
}
