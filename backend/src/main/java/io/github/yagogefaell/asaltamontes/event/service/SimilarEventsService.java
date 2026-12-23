package io.github.yagogefaell.asaltamontes.event.service;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.yagogefaell.asaltamontes.common.exceptions.BadRequestException;
import io.github.yagogefaell.asaltamontes.common.i18n.MessageKey;
import io.github.yagogefaell.asaltamontes.event.dto.EventSummaryDto;
import io.github.yagogefaell.asaltamontes.event.repository.EventRepository;
import io.github.yagogefaell.asaltamontes.event.repository.EventSearchRepository.Around;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;

/**
 * T78 (D-062): while she creates an event, the published ones she can see that start close to its time and place, so she
 * can join one instead of making a second one. Only a notice: it never stops her from publishing.
 */
@Service
public class SimilarEventsService {

    public static final int LIMIT = 3;

    private final EventRepository eventRepository;
    private final double radiusKm;
    private final Duration window;

    public SimilarEventsService(EventRepository eventRepository,
            @Value("${asaltamontes.events.similar.radius-km:1}") double radiusKm,
            @Value("${asaltamontes.events.similar.window-minutes:60}") int windowMinutes) {
        this.eventRepository = eventRepository;
        this.radiusKm = radiusKm;
        this.window = Duration.ofMinutes(windowMinutes);
    }

    @Transactional(readOnly = true)
    public List<EventSummaryDto> similar(UserAccount user, Instant startsAt, double latitude, double longitude) {
        if (!(latitude >= -90 && latitude <= 90 && longitude >= -180 && longitude <= 180)) { // NaN too
            throw new BadRequestException(MessageKey.of("event.coordinates.invalid"));
        }
        Instant now = Instant.now();
        if (startsAt.isBefore(now.minus(window)) || startsAt.isAfter(now.plus(EventService.MAX_AHEAD))) {
            // Nothing to join that long ago or that far ahead (and no overflow with an extreme date)
            return List.of();
        }
        Instant to = startsAt.plus(window);
        if (!to.isAfter(now)) {
            return List.of(); // nothing that close to a time already gone can still be joined
        }
        return eventRepository.similar(user.getId(), now, startsAt.minus(window), to,
                new Around(latitude, longitude, radiusKm), LIMIT);
    }
}
