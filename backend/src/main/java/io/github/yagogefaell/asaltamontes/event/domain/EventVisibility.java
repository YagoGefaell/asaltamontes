package io.github.yagogefaell.asaltamontes.event.domain;

/**
 * Who sees an event (and so its exact point, D-056). PUBLIC: everyone. COMMUNITY: the members of its community.
 * FRIENDS (T72, D-059): a personal event, outside a community, that only her friends see: the accounts she follows and
 * that follow her (a pending request does not count), besides her and whoever is already in it.
 */
public enum EventVisibility {
    PUBLIC,
    COMMUNITY,
    FRIENDS
}
