package io.github.yagogefaell.asaltamontes.event.service;

import java.time.Instant;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import io.github.yagogefaell.asaltamontes.community.service.CommunityEventVisibilityChanged;
import io.github.yagogefaell.asaltamontes.event.repository.EventRepository;
import io.github.yagogefaell.asaltamontes.user.service.PersonalEventVisibilityChanged;
import lombok.RequiredArgsConstructor;

/**
 * T94 (D-075): who sees the events is a setting of the community or of the user. Changing it moves the future events
 * already created (published or drafts; the past and cancelled ones keep theirs). It runs inside the transaction of the
 * change, so both are saved or neither. Whoever is already in an event keeps seeing it (EventRepository.canView).
 */
@Component
@RequiredArgsConstructor
public class EventVisibilitySettings {

    private final EventRepository eventRepository;

    @EventListener
    public void onCommunityChanged(CommunityEventVisibilityChanged change) {
        eventRepository.setFutureVisibilityOfCommunity(change.communityId(), change.visibility().name(), Instant.now());
    }

    @EventListener
    public void onPersonalChanged(PersonalEventVisibilityChanged change) {
        eventRepository.setFuturePersonalVisibility(change.userId(), change.visibility().name(), Instant.now());
    }
}
