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
import io.github.yagogefaell.asaltamontes.event.dto.UpcomingNearDto;
import io.github.yagogefaell.asaltamontes.event.repository.EventRepository;
import io.github.yagogefaell.asaltamontes.event.repository.EventSearchRepository.Around;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import io.github.yagogefaell.asaltamontes.user.domain.UserProfile;
import io.github.yagogefaell.asaltamontes.user.repository.UserProfileRepository;

/**
 * «Próximas cerca de ti» (T59a, brief V-1): the events of her communities and the public ones around her zone, soonest
 * first. When the first 7 days within the radius give fewer than {@code minimum}, it looks 14 days ahead and further away.
 * Without a zone, only her communities count.
 */
@Service
public class UpcomingNearService {

    public static final int DEFAULT_LIMIT = 10;
    public static final int MAX_LIMIT = 20;

    private final EventRepository eventRepository;
    private final UserProfileRepository userProfileRepository;
    private final int radiusKm;
    private final int wideRadiusKm;
    private final int days;
    private final int wideDays;
    private final int minimum;

    public UpcomingNearService(EventRepository eventRepository, UserProfileRepository userProfileRepository,
            @Value("${asaltamontes.events.upcoming-near.radius-km:25}") int radiusKm,
            @Value("${asaltamontes.events.upcoming-near.wide-radius-km:50}") int wideRadiusKm,
            @Value("${asaltamontes.events.upcoming-near.days:7}") int days,
            @Value("${asaltamontes.events.upcoming-near.wide-days:14}") int wideDays,
            @Value("${asaltamontes.events.upcoming-near.minimum:3}") int minimum) {
        this.eventRepository = eventRepository;
        this.userProfileRepository = userProfileRepository;
        this.radiusKm = radiusKm;
        this.wideRadiusKm = wideRadiusKm;
        this.days = days;
        this.wideDays = wideDays;
        this.minimum = minimum;
    }

    @Transactional(readOnly = true)
    public UpcomingNearDto upcomingNear(UserAccount user, Integer limit) {
        int size = limit == null ? DEFAULT_LIMIT : limit;
        if (size < 1 || size > MAX_LIMIT) {
            throw new BadRequestException(MessageKey.of("event.upcoming.limit", String.valueOf(MAX_LIMIT)));
        }
        UserProfile profile = userProfileRepository.findById(user.getId()).orElse(null);
        boolean hasZone = profile != null && profile.getHomeLat() != null && profile.getHomeLng() != null;
        Instant now = Instant.now();

        // At least `minimum` rows, so a small limit does not hide that the first week is nearly empty
        int fetch = Math.max(size, minimum);
        List<EventSummaryDto> events = find(user, profile, hasZone, now, days, radiusKm, fetch);
        int usedDays = days;
        int usedRadius = radiusKm;
        if (events.size() < minimum) {
            events = find(user, profile, hasZone, now, wideDays, wideRadiusKm, fetch);
            usedDays = wideDays;
            usedRadius = wideRadiusKm;
        }
        return new UpcomingNearDto(events.size() > size ? events.subList(0, size) : events, usedDays,
                hasZone ? usedRadius : null);
    }

    private List<EventSummaryDto> find(UserAccount user, UserProfile profile, boolean hasZone, Instant now, int windowDays,
            int radius, int fetch) {
        Around around = hasZone
                ? new Around(profile.getHomeLat().doubleValue(), profile.getHomeLng().doubleValue(), radius)
                : null;
        return eventRepository.upcomingNear(user.getId(), now, now.plus(Duration.ofDays(windowDays)), around, fetch);
    }
}
