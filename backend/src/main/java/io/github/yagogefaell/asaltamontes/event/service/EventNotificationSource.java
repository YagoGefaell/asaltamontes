package io.github.yagogefaell.asaltamontes.event.service;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.yagogefaell.asaltamontes.event.domain.AttendeeStatus;
import io.github.yagogefaell.asaltamontes.event.repository.EventAttendeeRepository;
import io.github.yagogefaell.asaltamontes.event.repository.EventRepository;
import lombok.RequiredArgsConstructor;

/**
 * What the notifications (T18) need to know about an event, so they do not reach into this domain's repositories
 * (D-001). Internal ids stay inside the backend.
 */
@Service
@RequiredArgsConstructor
public class EventNotificationSource {

    /**
     * The bits a notification shows: the title and the start with the event's own zone (D-019). {@code inSeries}: an
     * occurrence of a series (T80c: its 24 h reminder offers «Esta semana no puedo»).
     */
    public record EventInfo(UUID publicId, String title, Instant startsAt, String timezone, Long organizerId, boolean inSeries) {

        public EventInfo(UUID publicId, String title, Instant startsAt, String timezone, Long organizerId) {
            this(publicId, title, startsAt, timezone, organizerId, false);
        }
    }

    private final EventRepository eventRepository;
    private final EventAttendeeRepository attendeeRepository;
    private final io.github.yagogefaell.asaltamontes.community.repository.CommunityMemberRepository memberRepository;

    /** T59d: the members of a community who are not banned, to tell them about its new event. */
    @Transactional(readOnly = true)
    public List<Long> activeMemberIds(Long communityId) {
        return memberRepository.findActiveMemberIds(communityId);
    }

    @Transactional(readOnly = true)
    public Optional<EventInfo> find(Long eventId) {
        return eventRepository.findById(eventId)
                .map(e -> new EventInfo(e.getPublicId(), e.getTitle(), e.getStartsAt(), e.getTimezone(), e.getOrganizer().getId(),
                        e.getSeries() != null));
    }

    /** Users with the event in one of the given states, in a single query. */
    @Transactional(readOnly = true)
    public List<Long> attendeeUserIds(Long eventId, Collection<AttendeeStatus> statuses) {
        return attendeeRepository.findUserIdsByStatuses(eventId, statuses);
    }
}
