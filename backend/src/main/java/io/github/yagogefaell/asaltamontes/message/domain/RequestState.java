package io.github.yagogefaell.asaltamontes.message.domain;

/**
 * T130a (D-083): her side of a private chat a stranger opened. Null on the participation = an ordinary chat (accepted,
 * or opened before T130).
 */
public enum RequestState {
    /** She has not decided: the chat waits in her requests, out of her chat list and counters. */
    PENDING,
    /** She deleted it: out of every list of hers; whoever sent it cannot write again for 30 days and is not told. */
    DELETED
}
