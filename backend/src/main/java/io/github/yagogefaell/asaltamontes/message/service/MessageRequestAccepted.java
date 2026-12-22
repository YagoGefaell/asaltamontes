package io.github.yagogefaell.asaltamontes.message.service;

import java.util.UUID;

/**
 * T130a (D-083): the recipient accepted a request (or answered it). Whoever sent it may write again; the sessions of both
 * are told after the commit. Internal ids: this event never leaves the backend.
 */
public record MessageRequestAccepted(UUID conversationId, Long recipientId, Long senderId) {
}
