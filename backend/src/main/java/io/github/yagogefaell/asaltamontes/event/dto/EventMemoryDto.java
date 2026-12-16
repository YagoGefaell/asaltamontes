package io.github.yagogefaell.asaltamontes.event.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import io.github.yagogefaell.asaltamontes.event.domain.EventType;

/**
 * T89a: what the «Recuerdo» card shows, for one who went (P5, brief D-2). Nothing that names anyone: no title (it is
 * free text), no organizer, no attendees. {@code place} is the meeting point only for a public event, else the city
 * (D-056.3). {@code next} is the next public event of the series or, failing that, of the community: its public link
 * ({@code /q/<id>}) works without a session (T60).
 */
public record EventMemoryDto(
    EventType type,
    Instant startsAt,
    String timezone,
    String place,
    BigDecimal distanceKm,
    String communityName,
    int attendeeCount,
    NextEvent next
) {

    public record NextEvent(UUID id, Instant startsAt, String timezone) {}
}
