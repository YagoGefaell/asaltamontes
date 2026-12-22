package io.github.yagogefaell.asaltamontes.message.service;

import java.util.UUID;

/**
 * T130a (D-083): the first message of a request was saved; one «X quiere hablarte» for the recipient. Published in the
 * transaction that saved it. Internal ids: this event never leaves the backend.
 */
public record MessageRequested(UUID conversationId, Long senderId, Long recipientId) {
}
