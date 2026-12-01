package io.github.yagogefaell.asaltamontes.event.domain;

public enum AttendeeStatus {
    GOING,
    WAITLIST,
    // T62a: «Puede que sí». No place, no chat, only the 24 h reminder; counted apart
    MAYBE,
    CANCELLED
}
