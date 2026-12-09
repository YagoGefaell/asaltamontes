package io.github.yagogefaell.asaltamontes.common.exceptions;

/**
 * She already has the most published events that are still to come (T78, D-062). 409 with the code
 * {@code OPEN_EVENTS_LIMIT}; the event can still be kept as a draft.
 */
public class OpenEventsLimitException extends ConflictException {

    public OpenEventsLimitException(int limit) {
        super("Ya tienes " + limit + " quedadas abiertas. Publica esta cuando pase alguna");
    }
}
