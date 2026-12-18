package io.github.yagogefaell.asaltamontes.message.service;

import io.github.yagogefaell.asaltamontes.message.dto.MessageDto;

/**
 * Published when a message is saved; ChatMessageBroadcaster sends it once the transaction commits.
 *
 * @param senderId internal id of the author, {@code null} for system messages. Never leaves the server: listeners that
 *                 run later (push) use it instead of the username, which may change or pass to someone else meanwhile
 *                 (BUG-135)
 */
public record MessageSentEvent(MessageDto message, Long senderId) {

    /** A system message: it has no author. */
    public static MessageSentEvent system(MessageDto message) {
        return new MessageSentEvent(message, null);
    }
}
