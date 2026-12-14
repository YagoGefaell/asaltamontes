package io.github.yagogefaell.asaltamontes.event.service;

/**
 * Someone joined an event (or its waitlist); the organizer is told (T18). Internal ids: never leaves the backend.
 * firstTime (T87a): she got a place and it is her first event, so the organizer gets {@link FirstTimerJoined} instead.
 */
public record EventAttendeeJoined(Long eventId, Long userId, boolean waitlisted, boolean firstTime) {

    public EventAttendeeJoined(Long eventId, Long userId, boolean waitlisted) {
        this(eventId, userId, waitlisted, false);
    }
}
