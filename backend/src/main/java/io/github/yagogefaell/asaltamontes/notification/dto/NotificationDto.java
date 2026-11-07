package io.github.yagogefaell.asaltamontes.notification.dto;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import io.github.yagogefaell.asaltamontes.notification.domain.NotificationType;

import java.util.List;

/**
 * What the API and the WebSocket send. No text: the client composes it from type + payload (D-019).
 * {@code actorCount}: people behind a grouped notification (T40c; 1 for the rest, minus the ones the recipient
 * blocked); {@code recentActors}: the latest of them, newest first (at most 3, {@code actor} is the first), never
 * including someone she blocked. A grouped notification keeps its {@code id} when it is updated.
 */
public record NotificationDto(UUID id, NotificationType type, ActorDto actor, TargetDto target,
                              Map<String, Object> payload, int actorCount, List<ActorDto> recentActors,
                              Instant readAt, Instant createdAt) {
}
