package io.github.yagogefaell.asaltamontes.event.domain;

import com.fasterxml.jackson.annotation.JsonAlias;

/** Kinds of event of the brief (Q-7, T57a): open run, community training, race («vamos juntas») and anything else. */
public enum EventType {
    MEETUP,
    TRAINING,
    RACE,
    // Was TRIP until V46: clients with an old cache may still send it
    @JsonAlias("TRIP")
    EVENT
}
