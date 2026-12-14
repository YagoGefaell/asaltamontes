package io.github.yagogefaell.asaltamontes.event.dto;

import java.time.Instant;

import io.github.yagogefaell.asaltamontes.event.domain.AttendeeStatus;

/**
 * One person in the attendee list of an event (T15b). waitlistPosition only for WAITLIST (1 = next one in).
 * attended (T79a): whether she went, null without confirming; only for whoever marks it (the organizer, or the
 * captains on a signed event), null for everybody else.
 * firstTime (T87a, D-067.1): this is her first event, so the others can welcome her. Only with a session (this list
 * is never public); never for the organizer.
 */
public record EventAttendeeDto(
    String username,
    String fullName,
    String profilePictureUrl,
    AttendeeStatus status,
    Integer waitlistPosition,
    Instant joinedAt,
    Boolean attended,
    boolean firstTime
) {
    public EventAttendeeDto withoutAttendance() {
        return new EventAttendeeDto(username, fullName, profilePictureUrl, status, waitlistPosition, joinedAt, null, firstTime);
    }
}
