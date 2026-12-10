package io.github.yagogefaell.asaltamontes.event.service;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.yagogefaell.asaltamontes.analytics.domain.ProductEventName;
import io.github.yagogefaell.asaltamontes.analytics.service.ProductEventRecorded;
import io.github.yagogefaell.asaltamontes.community.domain.Community;
import io.github.yagogefaell.asaltamontes.event.domain.Event;
import io.github.yagogefaell.asaltamontes.event.domain.EventSchedule;
import io.github.yagogefaell.asaltamontes.event.domain.EventStatus;
import io.github.yagogefaell.asaltamontes.event.domain.EventVisibility;
import io.github.yagogefaell.asaltamontes.event.dto.PublicEventDto;
import io.github.yagogefaell.asaltamontes.event.repository.EventRepository;
import lombok.RequiredArgsConstructor;

/**
 * T60a: the events anyone can see from a shared link, without a session. Only published, public and not over yet, of an
 * account that is not leaving (T24c); everything else is the same empty answer (404), so nothing can be guessed.
 */
@Service
@RequiredArgsConstructor
public class PublicEventService {

    private final EventRepository eventRepository;
    private final ApplicationEventPublisher eventPublisher;

    @Transactional(readOnly = true)
    public Optional<PublicEventDto> find(UUID publicId) {
        return eventRepository.findByPublicId(publicId).filter(PublicEventService::isPublic).map(PublicEventService::toDto);
    }

    /**
     * {@link #find}, from the page of a shared link opened without a session (T60b): measured as
     * {@code enlace_quedada_abierto} without a session (T69a). Not for the preview of WhatsApp, which reads {@code /q/}.
     * {@code clientKey} (the client's address, cut as for the rate limits) only counts one open per client and event every
     * half hour, in memory: it is never stored.
     */
    @Transactional(readOnly = true)
    public Optional<PublicEventDto> open(UUID publicId, String clientKey) {
        return eventRepository.findByPublicId(publicId).filter(PublicEventService::isPublic).map(event -> {
            eventPublisher.publishEvent(new ProductEventRecorded(ProductEventName.ENLACE_QUEDADA_ABIERTO, null, event.getId(),
                    event.getCommunity() == null ? null : event.getCommunity().getId(), ProductEventRecorded.props("session", false),
                    clientKey == null ? null : "open:" + clientKey + ":" + event.getId()));
            return toDto(event);
        });
    }

    static boolean isPublic(Event event) {
        return event.getStatus() == EventStatus.SCHEDULED
                && event.getVisibility() == EventVisibility.PUBLIC
                && event.getOrganizer().getDeletionRequestedAt() == null
                && event.getOrganizer().getDeletedAt() == null
                // Suspended by the administration: not open to the whole internet (nor, with T60c, an invitation)
                && !event.getOrganizer().isSuspended()
                && !EventSchedule.isOver(event.getStartsAt(), event.getEndsAt(), Instant.now());
    }

    private static PublicEventDto toDto(Event event) {
        Community community = event.getCommunity();
        // D-067.2: without a session, who organizes is told only for an official community; a person is never named
        boolean official = event.isHostedByCommunity() && community != null && community.getVerifiedAt() != null;
        return new PublicEventDto(event.getPublicId(), event.getTitle(), event.getType(), event.getStartsAt(),
                event.getTimezone(), event.getDurationMin(), event.getCity(), event.getDistanceKm(), event.getElevationGainM(),
                event.getLevel(), event.getTerrain(), event.getPaceMinSPerKm(), event.getPaceMaxSPerKm(),
                event.isNoOneLeftBehind(), event.getCapacity(), event.getAttendeeCount(),
                official ? community.getName() : null, official ? community.getSlug() : null);
    }
}
