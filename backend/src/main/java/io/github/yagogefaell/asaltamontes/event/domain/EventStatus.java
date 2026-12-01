package io.github.yagogefaell.asaltamontes.event.domain;

/**
 * Status of an event. DRAFT, SCHEDULED (published) and CANCELLED are stored; FINISHED is derived from the dates
 * (EventService). A DRAFT is seen only by whoever can edit it and is published with POST /api/events/{id}/publish (T57b).
 */
public enum EventStatus {
    DRAFT,
    SCHEDULED,
    CANCELLED,
    FINISHED
}
