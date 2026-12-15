package io.github.yagogefaell.asaltamontes.message.dto;

import io.github.yagogefaell.asaltamontes.message.domain.ManagedBy;

/**
 * The two halves of the chat list (T67, brief M-1): the chats of events still open (until 7 days after the end) and
 * the private ones, where the groups of users also go (D-052.5). Community chats are archived and listed in neither.
 */
public enum InboxFilter {
    EVENTS,
    PRIVATE;

    public static InboxFilter of(ManagedBy managedBy) {
        return managedBy == ManagedBy.EVENT ? EVENTS : PRIVATE;
    }
}
