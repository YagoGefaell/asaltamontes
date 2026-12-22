package io.github.yagogefaell.asaltamontes.message.dto;

import java.util.UUID;

/**
 * Sent to /user/queue/request-accepted when a request is accepted (T130a): whoever sent it may write again, and the
 * other sessions of whoever accepted it move the chat from the requests to the list.
 */
public record MessageRequestAcceptedDto(UUID conversationId) {
}
