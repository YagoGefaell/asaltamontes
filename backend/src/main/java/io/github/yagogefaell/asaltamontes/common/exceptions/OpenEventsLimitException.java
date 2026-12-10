package io.github.yagogefaell.asaltamontes.common.exceptions;

/**
 * She already has the most published events that are still to come (T78, D-062). 409 with the code
 * {@code OPEN_EVENTS_LIMIT}; the event can still be kept as a draft. A captain publishing someone else's draft is told it is
 * its organizer's limit, not hers.
 */
public class OpenEventsLimitException extends ConflictException {

    public OpenEventsLimitException(int limit, boolean own) {
        super(own
                ? "Ya tienes " + limit + " quedadas abiertas. Publica esta cuando pase alguna"
                : "Su organizadora ya tiene " + limit + " quedadas abiertas. Publícala cuando pase alguna");
    }
}
