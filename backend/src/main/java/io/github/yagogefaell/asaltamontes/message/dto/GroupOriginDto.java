package io.github.yagogefaell.asaltamontes.message.dto;

import java.time.Instant;
import java.util.UUID;

import io.github.yagogefaell.asaltamontes.message.domain.ManagedBy;

/**
 * What a managed group belongs to (T29r): a community (reached by {@code slug}) or an event (by {@code id}). An event
 * also says when it starts and in which zone, for the subtitle of its chat (T108); both are null for a community.
 */
public record GroupOriginDto(ManagedBy type, String slug, UUID id, String name, Instant startsAt, String timezone) {}
