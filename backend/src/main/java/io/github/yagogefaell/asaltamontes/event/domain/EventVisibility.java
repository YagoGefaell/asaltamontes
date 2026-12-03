package io.github.yagogefaell.asaltamontes.event.domain;

/**
 * Who sees an event (and so its exact point, D-056). PUBLIC: everyone. COMMUNITY: the members of its community.
 * FRIENDS (T72, D-059): a personal event, outside a community, that only her friends see: the accounts she follows and
 * that follow her (a pending request does not count), besides her and whoever is already in it.
 */
public enum EventVisibility {
    PUBLIC,
    COMMUNITY,
    // T94 (Yago, #417): a personal event for the accounts that follow her (accepted; a pending request does not count)
    FOLLOWERS,
    FRIENDS;

    /** Personal only: no community. */
    public boolean isPersonal() {
        return this == FOLLOWERS || this == FRIENDS;
    }

    /** How narrow it is: a request can only make an event narrower than its setting (T94). */
    public int narrowness() {
        return switch (this) {
            case PUBLIC -> 0;
            case COMMUNITY, FOLLOWERS -> 1;
            case FRIENDS -> 2;
        };
    }
}
