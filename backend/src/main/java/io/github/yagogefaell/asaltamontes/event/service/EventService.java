package io.github.yagogefaell.asaltamontes.event.service;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.yagogefaell.asaltamontes.analytics.domain.EventOrigin;
import io.github.yagogefaell.asaltamontes.analytics.domain.ProductEventName;
import io.github.yagogefaell.asaltamontes.analytics.domain.ProductEventName.PublishedFields;
import io.github.yagogefaell.asaltamontes.analytics.domain.ShareChannel;
import io.github.yagogefaell.asaltamontes.analytics.service.ProductEventRecorded;
import io.github.yagogefaell.asaltamontes.auth.service.VerifiedGuard;
import io.github.yagogefaell.asaltamontes.common.exceptions.BadRequestException;
import io.github.yagogefaell.asaltamontes.common.exceptions.ConflictException;
import io.github.yagogefaell.asaltamontes.common.exceptions.ForbiddenException;
import io.github.yagogefaell.asaltamontes.common.exceptions.IncompleteEventException;
import io.github.yagogefaell.asaltamontes.common.exceptions.NotFoundException;
import io.github.yagogefaell.asaltamontes.common.exceptions.UserNotFoundException;
import io.github.yagogefaell.asaltamontes.community.domain.Community;
import io.github.yagogefaell.asaltamontes.community.domain.CommunityMember;
import io.github.yagogefaell.asaltamontes.community.domain.CommunityRole;
import io.github.yagogefaell.asaltamontes.community.domain.MemberStatus;
import io.github.yagogefaell.asaltamontes.community.repository.CommunityMemberRepository;
import io.github.yagogefaell.asaltamontes.community.repository.CommunityRepository;
import io.github.yagogefaell.asaltamontes.event.domain.AttendanceSource;
import io.github.yagogefaell.asaltamontes.event.domain.AttendeeStatus;
import io.github.yagogefaell.asaltamontes.event.domain.Event;
import io.github.yagogefaell.asaltamontes.event.domain.EventAttendee;
import io.github.yagogefaell.asaltamontes.event.domain.EventSchedule;
import io.github.yagogefaell.asaltamontes.event.domain.EventStatus;
import io.github.yagogefaell.asaltamontes.event.domain.EventSeries;
import io.github.yagogefaell.asaltamontes.event.domain.EventVisibility;
import io.github.yagogefaell.asaltamontes.event.domain.SeriesTemplate;
import io.github.yagogefaell.asaltamontes.event.domain.Tag;
import io.github.yagogefaell.asaltamontes.event.dto.CreateEventDto;
import io.github.yagogefaell.asaltamontes.event.dto.EventAttendeeDto;
import io.github.yagogefaell.asaltamontes.event.dto.EventDetailsDto;
import io.github.yagogefaell.asaltamontes.event.dto.EventFilter;
import io.github.yagogefaell.asaltamontes.event.dto.EventSeriesDto;
import io.github.yagogefaell.asaltamontes.event.dto.EventSummaryDto;
import io.github.yagogefaell.asaltamontes.event.dto.TagDto;
import io.github.yagogefaell.asaltamontes.event.dto.UpdateEventDto;
import io.github.yagogefaell.asaltamontes.event.repository.EventAttendeeRepository;
import io.github.yagogefaell.asaltamontes.event.repository.EventRepository;
import io.github.yagogefaell.asaltamontes.event.repository.EventSeriesRepository;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccountRole;
import io.github.yagogefaell.asaltamontes.user.service.BlockService;
import io.github.yagogefaell.asaltamontes.user.service.AccountDeactivated;
import io.github.yagogefaell.asaltamontes.user.service.UserBlocked;
import io.github.yagogefaell.asaltamontes.user.service.ProfileAccess;
import io.github.yagogefaell.asaltamontes.user.domain.UserProfile;
import io.github.yagogefaell.asaltamontes.user.repository.UserAccountRepository;
import io.github.yagogefaell.asaltamontes.user.repository.UserFollowRepository;
import jakarta.persistence.EntityManager;
import io.github.yagogefaell.asaltamontes.infrastructure.ratelimit.UserActionLimiter;
import io.github.yagogefaell.asaltamontes.message.service.EventChatService;
import io.github.yagogefaell.asaltamontes.media.domain.MediaPurpose;
import io.github.yagogefaell.asaltamontes.media.repository.MediaRepository;
import io.github.yagogefaell.asaltamontes.media.service.MediaCleanupService;
import io.github.yagogefaell.asaltamontes.media.service.MediaReferenceService;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class EventService {

    private static final List<String> REQUIRED_FIELDS = List.of("title", "type", "startsAt", "timezone");
    public static final Duration DEFAULT_DURATION = EventSchedule.DEFAULT_DURATION;
    private static final int MAX_PAGE = 50;
    private static final int Q_MIN = 2;
    private static final int Q_MAX = 80;
    /** T84: the pace of the filter, the same bounds as the pace of an event (seconds per km). */
    private static final int PACE_MIN = 120;
    private static final int PACE_MAX = 1200;
    private static final int TAG_MAX = 40;
    private static final int MAX_DURATION_MIN = 10080;
    /** BUG-191: the longest an event lasts, also when only its end is sent (the same bound as the duration). */
    private static final Duration MAX_SPAN = Duration.ofMinutes(MAX_DURATION_MIN);
    /** BUG-190: how far ahead an event can start (no race is announced earlier; no overflow with an extreme date). */
    public static final Duration MAX_AHEAD = Duration.ofDays(3 * 366);
    /** BUG-190: the dates a listing filters by; wider than any event, narrower than what PostgreSQL stores. */
    private static final Instant FILTER_MIN = Instant.parse("2000-01-01T00:00:00Z");
    private static final Duration FILTER_MAX_AHEAD = Duration.ofDays(10 * 366);
    /** T79a (D-063.2): how long after the celebration who went can still be marked. */
    static final Duration ATTENDANCE_WINDOW = Duration.ofDays(7);

    private final EventRepository eventRepository;
    private final EventAttendeeRepository attendeeRepository;
    private final CommunityRepository communityRepository;
    private final CommunityMemberRepository communityMemberRepository;
    private final UserAccountRepository userAccountRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final EntityManager entityManager;
    private final UserActionLimiter limiter;
    private final VerifiedGuard verifiedGuard;
    private final BlockService blockService;
    private final ProfileAccess profileAccess;
    private final EventChatService eventChat;
    private final UserFollowRepository followRepository;
    private final OpenEventsLimit openEventsLimit;
    private final EventSeriesRepository seriesRepository;
    private final MediaReferenceService mediaReferences;
    private final MediaCleanupService mediaCleanup;
    private final MediaRepository mediaRepository;
    private final TagService tagService;

    /** Creates the event; the organizer is its first attendee (GOING). */
    @Transactional
    public EventDetailsDto create(CreateEventDto request, UserAccount organizer) {
        verifiedGuard.require(organizer);
        limiter.eventCreate(organizer.getId());
        Instant now = Instant.now();
        if (!request.startsAt().isAfter(now)) {
            throw new BadRequestException("El evento tiene que empezar en el futuro");
        }
        requireNotTooFar(request.startsAt(), now);
        Instant endsAt = endFrom(request.startsAt(), request.durationMin(), request.endsAt());
        validateEnd(request.startsAt(), endsAt);
        validateSpan(request.startsAt(), endsAt);
        validateCoordinates(request.latitude(), request.longitude());
        validatePace(request.paceMinSPerKm(), request.paceMaxSPerKm());
        validateLink(request.routeUrl());
        validateLink(request.externalUrl());

        // T94 (D-075): who sees it comes from the setting of its community or of the organizer (below); a request can only
        // narrow it (an old client always sends PUBLIC, which never widens a «Solo miembros» or «Solo amigas»)
        EventVisibility visibility = request.visibility() == null ? EventVisibility.PUBLIC : request.visibility();
        boolean hosted = Boolean.TRUE.equals(request.hostedByCommunity());
        Community community = null;
        if (request.communityId() != null && visibility.isPersonal()) {
            throw new BadRequestException("Una quedada solo para amigas o seguidoras no puede ser de una comunidad");
        }
        if (request.communityId() != null) {
            community = communityRepository.findForShareByPublicId(request.communityId())
                    .orElseThrow(() -> new NotFoundException("Comunidad no encontrada"));
            // Yago, 2026-11-30: any active member can put her event in the community; only its staff can sign it as the community
            boolean allowed = isActiveMember(community.getId(), organizer.getId())
                    && (!hosted || isCommunityStaff(community.getId(), organizer.getId()));
            if (!allowed) {
                throw new ForbiddenException(hosted
                        ? "Solo las capitanas pueden crear quedadas en nombre de la comunidad"
                        : "Tienes que ser miembro de la comunidad para crear quedadas en ella");
            }
        } else if (visibility == EventVisibility.COMMUNITY) {
            throw new BadRequestException("Un evento solo para miembros necesita una comunidad");
        } else if (hosted) {
            throw new BadRequestException("Una quedada en nombre de una comunidad necesita la comunidad");
        }

        Event event = new Event();
        event.setTitle(request.title().strip());
        event.setDescription(request.description());
        event.setType(request.type());
        event.setStartsAt(request.startsAt());
        event.setEndsAt(endsAt);
        event.setDurationMin(durationFrom(request.startsAt(), request.durationMin(), endsAt));
        event.setTimezone(EventTimezones.require(request.timezone()));
        event.setMeetingPointName(request.meetingPointName());
        event.setLatitude(request.latitude());
        event.setLongitude(request.longitude());
        event.setCity(request.city());
        event.setDistanceKm(request.distanceKm());
        event.setElevationGainM(request.elevationGainM());
        event.setCapacity(request.capacity());
        event.setLevel(request.level());
        event.setTerrain(request.terrain());
        event.setPaceMinSPerKm(request.paceMinSPerKm());
        event.setPaceMaxSPerKm(request.paceMaxSPerKm());
        event.setNoOneLeftBehind(Boolean.TRUE.equals(request.noOneLeftBehind()));
        event.setRouteUrl(request.routeUrl());
        event.setExternalUrl(request.externalUrl());
        event.setHostedByCommunity(hosted);
        // T87a «Qué saber»
        event.setWhatToBring(blankToNull(request.whatToBring()));
        event.setHasStop(Boolean.TRUE.equals(request.hasStop()));
        event.setStopNote(event.isHasStop() ? blankToNull(request.stopNote()) : null);
        event.setRegroupPoint(blankToNull(request.regroupPoint()));
        // T84 (D-066.6): only the active list, at most 3
        event.setTags(tagService.resolve(request.tags()));
        if (request.meetingPointPhotoMediaId() != null) {
            MediaReferenceService.Linked photo = mediaReferences.link(request.meetingPointPhotoMediaId(), null,
                    MediaPurpose.EVENT_IMAGE, organizer.getId(), null);
            event.setMeetingPointPhotoMediaId(photo.mediaId());
            event.setMeetingPointPhotoUrl(photo.url());
        }
        EventVisibility setting = settingOf(community, organizer);
        EventVisibility chosen;
        if (Boolean.TRUE.equals(request.customVisibility()) && request.visibility() != null) {
            // T95 (D-076): chosen for this event, also wider than the setting (a public one now and then)
            requireMayChoose(community, organizer, visibility);
            chosen = visibility;
        } else {
            chosen = visibility.narrowness() > setting.narrowness() ? visibility : setting;
        }
        event.setVisibility(chosen);
        event.setVisibilityCustom(chosen != setting);
        event.setCommunity(community);
        // T57b: false keeps a draft; true or absent needs everything (Q-4). BUG-151: absent no longer publishes without a
        // meeting point, or the event is left out of the map
        boolean draft = Boolean.FALSE.equals(request.publish());
        event.setStatus(draft ? EventStatus.DRAFT : EventStatus.SCHEDULED);
        if (!draft) {
            requireComplete(event);
            // T78 (D-062): the fourth open one waits; she can still keep it as a draft
            openEventsLimit.check(organizer.getId(), community, hosted, organizer.getId());
        }
        // The principal comes from another persistence context: use a managed reference (lazy profile, T15a)
        event.setOrganizer(userAccountRepository.getReferenceById(organizer.getId()));
        event.setAttendeeCount(1);
        event = eventRepository.save(event);

        attendeeRepository.save(new EventAttendee(event, event.getOrganizer(), AttendeeStatus.GOING));
        if (!draft) {
            eventChat.ensureChat(event.getId());
            announceToMembers(event, organizer.getId());
            recordPublished(event, organizer.getId());
        }
        return toDetails(event, organizer, AttendeeStatus.GOING);
    }

    /**
     * Publishes a draft (T57b, Q-4): only with a real meeting point, distance, level and terrain (422 with what is missing).
     * Already published: returned as it is. The attendees it had before going back to draft (D-052.8) are told it is on.
     */
    @Transactional
    public EventDetailsDto publish(UUID eventPublicId, UserAccount user) {
        limiter.eventEdit(user.getId());
        Event event = findEditable(eventPublicId, user);
        if (event.getStatus() == EventStatus.DRAFT) {
            if (!canPublish(event, user)) {
                throw new ForbiddenException("Solo su organizadora puede publicar esta quedada");
            }
            if (!event.getStartsAt().isAfter(Instant.now())) {
                throw new BadRequestException("El evento tiene que empezar en el futuro");
            }
            requireComplete(event);
            // T78: the limit is its organizer's, also when a captain publishes one signed by the community
            openEventsLimit.check(event.getOrganizer().getId(), event.getCommunity(), event.isHostedByCommunity(), user.getId());
            event.setStatus(EventStatus.SCHEDULED);
            eventRepository.saveAndFlush(event);
            eventChat.ensureChat(event.getId());
            // Places freed while it was a draft (capacity raised): the waitlist moves up now, not before
            if (hasFreePlace(event) && attendeeRepository.countWaitlist(event.getId()) > 0) {
                promoteFromWaitlist(event);
                entityManager.refresh(event);
            }
            if (event.getAttendeeCount() > 1 || attendeeRepository.countWaitlist(event.getId()) > 0) {
                eventPublisher.publishEvent(new EventUpdated(event.getId(), user.getId(), List.of("meetingPoint")));
            }
            announceToMembers(event, user.getId());
            recordPublished(event, user.getId());
        }
        return toDetails(event, user, attendeeRepository.findStatus(event.getId(), user.getId()).orElse(null));
    }

    /** T69a: {@code quedada_publicada}, by who published it, with who signs it, its type and the optional fields filled. */
    private void recordPublished(Event event, Long actorId) {
        List<String> filled = new ArrayList<>();
        if (event.getDescription() != null && !event.getDescription().isBlank()) filled.add(PublishedFields.DESCRIPTION);
        if (event.getElevationGainM() != null) filled.add(PublishedFields.ELEVATION);
        if (event.getCapacity() != null) filled.add(PublishedFields.CAPACITY);
        if (event.getPaceMinSPerKm() != null || event.getPaceMaxSPerKm() != null) filled.add(PublishedFields.PACE);
        if (event.isNoOneLeftBehind()) filled.add(PublishedFields.NO_ONE_LEFT_BEHIND);
        if (event.getDurationMin() != null) filled.add(PublishedFields.DURATION);
        if (event.getRouteUrl() != null) filled.add(PublishedFields.ROUTE);
        if (event.getExternalUrl() != null) filled.add(PublishedFields.REGISTRATION_LINK);
        Community community = event.getCommunity();
        eventPublisher.publishEvent(new ProductEventRecorded(ProductEventName.QUEDADA_PUBLICADA, actorId, event.getId(),
                community == null ? null : community.getId(), ProductEventRecorded.props(
                        "organizer", event.isHostedByCommunity() ? "COMMUNITY" : "USER",
                        "type", event.getType(),
                        "filled", filled)));
    }

    /** T69a: {@code asistencia_cambiada}, only when her status really changed. */
    private void recordAttendance(Event event, Long userId, AttendeeStatus status, EventOrigin origin) {
        eventPublisher.publishEvent(new ProductEventRecorded(ProductEventName.ASISTENCIA_CAMBIADA, userId, event.getId(),
                communityIdOf(event), ProductEventRecorded.props("status", status, "origin", origin)));
    }

    private static Long communityIdOf(Event event) {
        return event.getCommunity() == null ? null : event.getCommunity().getId();
    }

    /**
     * T59d (V-3): an event of a community, just published, is announced to its members when one of its captains publishes
     * it, signed by the community or not (T75, D-077). The notice says which.
     */
    private void announceToMembers(Event event, Long actorId) {
        Community community = event.getCommunity();
        if (community != null && isCommunityStaff(community.getId(), actorId)) {
            eventPublisher.publishEvent(new CommunityEventPublished(event.getId(), actorId, community.getId(),
                    community.getSlug(), community.getName(), event.isHostedByCommunity()));
        }
    }

    /** T79c: at most this many «¿Fuiste?» cards on Home. */
    static final int PENDING_ATTENDANCE_LIMIT = 3;

    /**
     * T79c: the celebrated events she was going to that still wait for her answer, the most recent first, at most 3, only
     * those she can still see (visibility, blocks with the organizer, an organizer leaving).
     */
    @Transactional(readOnly = true)
    public List<io.github.yagogefaell.asaltamontes.event.dto.PendingAttendanceDto> pendingAttendance(UserAccount user) {
        Instant since = Instant.now().minus(ATTENDANCE_WINDOW);
        return attendeeRepository.findPendingAttendance(user.getId(), since, Limit.of(PENDING_ATTENDANCE_LIMIT * 3)).stream()
                .map(id -> eventRepository.findById(id).orElse(null))
                .filter(event -> event != null && canView(event, user) && !isBlockedFromEvent(event, user))
                .limit(PENDING_ATTENDANCE_LIMIT)
                .map(event -> new io.github.yagogefaell.asaltamontes.event.dto.PendingAttendanceDto(
                        event.getPublicId(), event.getTitle(), event.getStartsAt(), event.getTimezone()))
                .toList();
    }

    /** Her drafts (T57b), soonest first: only the ones she organizes, which nobody else sees. */
    @Transactional(readOnly = true)
    public Page<EventSummaryDto> drafts(UserAccount user, Pageable pageable) {
        Pageable page = PageRequest.of(pageable.getPageNumber(), Math.min(pageable.getPageSize(), MAX_PAGE));
        return eventRepository.drafts(user.getId(), page);
    }

    /** 404 also when the user may not see it (COMMUNITY events for non-members), so it cannot be guessed. */
    @Transactional(readOnly = true)
    public EventDetailsDto get(UUID eventPublicId, UserAccount user) {
        return get(eventPublicId, user, null);
    }

    /**
     * T69a: with an {@code origin} (the frontend sends it on the first load of the page, not on reloads of the data) the
     * view is measured as {@code quedada_vista}; arriving from a shared link, also as {@code enlace_quedada_abierto}.
     */
    @Transactional(readOnly = true)
    public EventDetailsDto get(UUID eventPublicId, UserAccount user, EventOrigin origin) {
        Event event = findVisible(eventPublicId, user);
        if (origin != null) {
            // One view per person and event every half hour: reloading or going back is not another one
            String once = user.getId() + ":" + event.getId();
            eventPublisher.publishEvent(new ProductEventRecorded(ProductEventName.QUEDADA_VISTA, user.getId(), event.getId(),
                    communityIdOf(event), ProductEventRecorded.props("origin", origin), "view:" + once));
            if (origin == EventOrigin.LINK) {
                eventPublisher.publishEvent(new ProductEventRecorded(ProductEventName.ENLACE_QUEDADA_ABIERTO, user.getId(),
                        event.getId(), communityIdOf(event), ProductEventRecorded.props("session", true), "open:" + once));
            }
        }
        return toDetails(event, user, attendeeRepository.findStatus(event.getId(), user.getId()).orElse(null));
    }

    /** T69a: she shared the link of an event she can see ({@code enlace_quedada_compartido}). 404 like {@link #get}. */
    @Transactional(readOnly = true)
    public void shared(UUID eventPublicId, UserAccount user, ShareChannel channel) {
        Event event = findVisible(eventPublicId, user);
        eventPublisher.publishEvent(new ProductEventRecorded(ProductEventName.ENLACE_QUEDADA_COMPARTIDO, user.getId(),
                event.getId(), communityIdOf(event), ProductEventRecorded.props("channel", channel)));
    }

    /** The event as an iCalendar file (T21); 404 also when the user may not see it, as in {@link #get}. */
    @Transactional(readOnly = true)
    public String calendar(UUID eventPublicId, UserAccount user) {
        return EventCalendar.ics(findVisible(eventPublicId, user), Instant.now());
    }

    @Transactional(readOnly = true)
    public Page<EventSummaryDto> search(UserAccount user, EventFilter filter, Pageable pageable) {
        validate(filter);
        Instant from = filter.from() != null ? filter.from() : Instant.now();
        Pageable page = PageRequest.of(pageable.getPageNumber(), Math.min(pageable.getPageSize(), MAX_PAGE));
        return eventRepository.search(user.getId(), from, filter, page);
    }

    /**
     * Upcoming events another user organizes that the caller can see (D-023): the usual visibility rules, in the
     * query. Never her attendance. Unknown or blocked in either direction: the same 404 (D-022).
     */
    @Transactional(readOnly = true)
    public Page<EventSummaryDto> searchByOrganizer(String username, UserAccount user, Instant from, Instant to,
            Pageable pageable) {
        Long organizerId = userAccountRepository.findVisibleByUsernameIgnoreCase(username)
                .filter(u -> !blockService.isBlockedEitherWay(user.getId(), u.getId()))
                .orElseThrow(() -> new UserNotFoundException(username)).getId();
        if (!profileAccess.canViewContent(user.getId(), organizerId)) {
            // Private profile she is not approved for (T23a, D-025): not even the events she organizes
            return Page.empty(pageable);
        }
        EventFilter byOrganizer = new EventFilter(from, to, null, null, null, null, null, null, null, null, null,
                false, false, null, false, organizerId);
        return search(user, byOrganizer, pageable);
    }

    /**
     * T90 (D-072): the events she went to (confirmed, D-063), the most recent first. They reveal where and when she runs,
     * so only she and her friends (they follow each other, D-059) may ask (403 for the rest, who only see the number);
     * each event, besides, only if the caller can see it. Unknown or blocked in either direction: the same 404 (D-022).
     */
    @Transactional(readOnly = true)
    public Page<EventSummaryDto> searchAttendedBy(String username, UserAccount user, Pageable pageable) {
        Long attendeeId = userAccountRepository.findVisibleByUsernameIgnoreCase(username)
                .filter(u -> !blockService.isBlockedEitherWay(user.getId(), u.getId()))
                .orElseThrow(() -> new UserNotFoundException(username)).getId();
        if (!attendeeId.equals(user.getId()) && !areFriends(attendeeId, user.getId())) {
            throw new ForbiddenException("Solo sus amigas ven a qué quedadas ha ido");
        }
        Pageable page = PageRequest.of(pageable.getPageNumber(), Math.min(pageable.getPageSize(), MAX_PAGE));
        return eventRepository.attended(user.getId(), attendeeId, page);
    }

    /** Upcoming events of a community, with the same visibility rules as the general listing. */
    @Transactional(readOnly = true)
    public Page<EventSummaryDto> searchByCommunity(String slug, UserAccount user, EventFilter filter, Pageable pageable) {
        UUID communityId = communityRepository.findCommunityBySlug(slug, user.getId())
                .orElseThrow(() -> new NotFoundException("Comunidad no encontrada")).id();
        EventFilter inCommunity = new EventFilter(filter.from(), filter.to(), filter.type(), communityId,
                filter.city(), filter.minDistance(), filter.maxDistance(), filter.minLat(), filter.maxLat(),
                filter.minLng(), filter.maxLng(), filter.organizerMe(), filter.attendingMe(), filter.q(),
                filter.followedByMe(), filter.organizerKey(), filter.traits());
        return search(user, inCommunity, pageable);
    }

    /**
     * T65b (D-053.5): the events of the community that are already over, the most recent first, for its wall. Same
     * visibility rules as the upcoming ones: an expelled user gets none (D-078).
     */
    @Transactional(readOnly = true)
    public Page<EventSummaryDto> pastOfCommunity(String slug, UserAccount user, Pageable pageable) {
        UUID communityId = communityRepository.findCommunityBySlug(slug, user.getId())
                .orElseThrow(() -> new NotFoundException("Comunidad no encontrada")).id();
        Pageable page = PageRequest.of(pageable.getPageNumber(), Math.min(pageable.getPageSize(), MAX_PAGE));
        return eventRepository.pastOfCommunity(user.getId(), communityId, Instant.now(), page);
    }

    private void validate(EventFilter f) {
        if (f.q() != null && (f.q().length() < Q_MIN || f.q().length() > Q_MAX)) {
            throw new BadRequestException("El texto de búsqueda debe tener entre " + Q_MIN + " y " + Q_MAX + " caracteres");
        }
        Instant now = Instant.now();
        for (Instant date : new Instant[] {f.from(), f.to()}) {
            if (date != null && (date.isBefore(FILTER_MIN) || date.isAfter(now.plus(FILTER_MAX_AHEAD)))) {
                throw new BadRequestException("La fecha no es válida");
            }
        }
        if (f.from() != null && f.to() != null && f.to().isBefore(f.from())) {
            throw new BadRequestException("'to' no puede ser anterior a 'from'");
        }
        if (f.minDistance() != null && f.maxDistance() != null && f.maxDistance().compareTo(f.minDistance()) < 0) {
            throw new BadRequestException("La distancia máxima no puede ser menor que la mínima");
        }
        if (f.traits() != null) {
            Integer pace = f.traits().paceSPerKm();
            if (pace != null && (pace < PACE_MIN || pace > PACE_MAX)) {
                throw new BadRequestException("Ritmo no válido");
            }
            if (f.traits().tag() != null && f.traits().tag().length() > TAG_MAX) {
                throw new BadRequestException("Etiqueta no válida");
            }
        }
                Double[] box = {f.minLat(), f.maxLat(), f.minLng(), f.maxLng()};
        long given = Arrays.stream(box).filter(Objects::nonNull).count();
        if (given == 0) {
            return;
        }
        if (given < 4) {
            throw new BadRequestException("El área necesita minLat, maxLat, minLng y maxLng");
        }
        if (f.minLat() < -90 || f.maxLat() > 90 || f.minLng() < -180 || f.maxLng() > 180
                || f.minLat() > f.maxLat() || f.minLng() > f.maxLng()) {
            throw new BadRequestException("El área no es válida");
        }
    }

    /**
     * PATCH semantics (D-020): a field absent from the body stays as it is, an explicit null clears it when it is
     * optional and is a 400 when it is required (title, type, startsAt, timezone).
     */
    @Transactional
    public EventDetailsDto update(UUID eventPublicId, UpdateEventDto changes, UserAccount user) {
        limiter.eventEdit(user.getId());
        requireRequiredFields(changes);
        Event event = findEditable(eventPublicId, user);
        // T80a (D-065): an occurrence edited by hand keeps its changes when the series is edited
        event.setSeriesDetached(event.getSeries() != null);
        List<String> changedFields = applyChanges(event, changes, user);
        if (event.getStatus() != EventStatus.DRAFT && !changedFields.isEmpty()) {
            eventPublisher.publishEvent(new EventUpdated(event.getId(), user.getId(), changedFields));
        }
        return toDetails(event, user, attendeeRepository.findStatus(event.getId(), user.getId()).orElse(null));
    }

    /** Title, type, startsAt and timezone can change but not be cleared (400). */
    static void requireRequiredFields(UpdateEventDto changes) {
        for (String required : REQUIRED_FIELDS) {
            if (changes.has(required) && valueOf(changes, required) == null) {
                throw new BadRequestException("El campo " + required + " no puede quedar vacío");
            }
        }
    }

    /**
     * Applies a PATCH to an editable event (checked by the caller) and writes it, with everything that follows from it
     * but the notification: the chat message, the reminders of a new date, the waitlist moving up. Returns what changed
     * that attendees care about (T18), for the caller to tell them, once per event or once for a whole series (T80a).
     */
    List<String> applyChanges(Event event, UpdateEventDto changes, UserAccount user) {
        Long eventId = event.getId();

        if (changes.has("noOneLeftBehind") && changes.noOneLeftBehind() == null) {
            throw new BadRequestException("El campo noOneLeftBehind no puede quedar vacío");
        }
        if (changes.has("hasStop") && changes.hasStop() == null) {
            throw new BadRequestException("El campo hasStop no puede quedar vacío");
        }
        if (changes.has("visibility") && changes.visibility() != null) {
            requireValidVisibility(event.getCommunity(), changes.visibility());
            requireMayChoose(event.getCommunity(), user, changes.visibility());
        }
        Instant startsAt = changes.has("startsAt") ? changes.startsAt() : event.getStartsAt();
        if (changes.has("startsAt")) {
            // Before adding the duration to it: an extreme date would overflow (BUG-190)
            requireNotTooFar(startsAt, Instant.now());
        }
        // T57a: the duration wins; an endsAt alone (old clients) still sets the end; with neither, the end follows the start
        Integer durationMin;
        Instant endsAt;
        if (changes.has("durationMin")) {
            durationMin = changes.durationMin();
            endsAt = endFrom(startsAt, durationMin, changes.has("endsAt") ? changes.endsAt() : null);
        } else if (changes.has("endsAt")) {
            endsAt = changes.endsAt();
            durationMin = durationFrom(startsAt, null, endsAt);
        } else {
            durationMin = event.getDurationMin();
            endsAt = durationMin != null ? startsAt.plus(Duration.ofMinutes(durationMin)) : event.getEndsAt();
        }
        Integer paceMin = changes.has("paceMinSPerKm") ? changes.paceMinSPerKm() : event.getPaceMinSPerKm();
        Integer paceMax = changes.has("paceMaxSPerKm") ? changes.paceMaxSPerKm() : event.getPaceMaxSPerKm();
        validatePace(paceMin, paceMax);
        if (changes.has("routeUrl")) validateLink(changes.routeUrl());
        if (changes.has("externalUrl")) validateLink(changes.externalUrl());
        if (changes.has("startsAt") && !startsAt.isAfter(Instant.now())) {
            throw new BadRequestException("El evento tiene que empezar en el futuro");
        }
        validateEnd(startsAt, endsAt);
        if (changes.has("startsAt") || changes.has("endsAt") || changes.has("durationMin")) {
            // Only when the dates change: an older event that lasts longer can still be edited (BUG-191)
            validateSpan(startsAt, endsAt);
        }
        Double latitude = changes.has("latitude") ? changes.latitude() : event.getLatitude();
        Double longitude = changes.has("longitude") ? changes.longitude() : event.getLongitude();
        validateCoordinates(latitude, longitude);
        String timezone = changes.has("timezone") ? EventTimezones.require(changes.timezone()) : event.getTimezone();
        boolean capacityChanges = changes.has("capacity");
        if (capacityChanges) {
            // Same order as join/leave, and with the current number of attendees
            lockAndRefresh(event);
        }
        Integer previousCapacity = event.getCapacity();
        if (capacityChanges && changes.capacity() != null && changes.capacity() < event.getAttendeeCount()) {
            throw new ConflictException("Ya hay " + event.getAttendeeCount() + " personas apuntadas: no puedes dejar menos plazas");
        }

        List<String> changedFields = changedNotifiableFields(event, startsAt, timezone, changes);
        if (event.getStatus() == EventStatus.SCHEDULED && !event.getStartsAt().isAfter(Instant.now())
                && startsAt.isAfter(Instant.now())) {
            // T78 (security review): one already started that moves to the future is open again, so it counts as a new one.
            // Before changing the entity: the count must not see it with its new date
            openEventsLimit.check(event.getOrganizer().getId(), event.getCommunity(), event.isHostedByCommunity(), user.getId());
        }

        if (changes.has("title")) event.setTitle(changes.title().strip());
        if (changes.has("description")) event.setDescription(changes.description());
        if (changes.has("type")) event.setType(changes.type());
        event.setStartsAt(startsAt);
        event.setEndsAt(endsAt);
        event.setDurationMin(durationMin);
        event.setTimezone(timezone);
        if (changes.has("meetingPointName")) event.setMeetingPointName(changes.meetingPointName());
        event.setLatitude(latitude);
        event.setLongitude(longitude);
        if (changes.has("city")) event.setCity(changes.city());
        if (changes.has("distanceKm")) event.setDistanceKm(changes.distanceKm());
        if (changes.has("elevationGainM")) event.setElevationGainM(changes.elevationGainM());
        if (capacityChanges) event.setCapacity(changes.capacity());
        if (changes.has("level")) event.setLevel(changes.level());
        if (changes.has("terrain")) event.setTerrain(changes.terrain());
        event.setPaceMinSPerKm(paceMin);
        event.setPaceMaxSPerKm(paceMax);
        if (changes.has("noOneLeftBehind")) event.setNoOneLeftBehind(changes.noOneLeftBehind());
        if (changes.has("routeUrl")) event.setRouteUrl(changes.routeUrl());
        if (changes.has("externalUrl")) event.setExternalUrl(changes.externalUrl());
        // T87a «Qué saber»
        if (changes.has("whatToBring")) event.setWhatToBring(blankToNull(changes.whatToBring()));
        if (changes.has("hasStop")) event.setHasStop(changes.hasStop());
        if (changes.has("stopNote")) event.setStopNote(blankToNull(changes.stopNote()));
        if (!event.isHasStop()) event.setStopNote(null);
        if (changes.has("regroupPoint")) event.setRegroupPoint(blankToNull(changes.regroupPoint()));
        if (changes.has("tags")) {
            // T84: replaced as a whole (a deactivated one she no longer sees goes away)
            event.getTags().clear();
            event.getTags().addAll(tagService.resolve(changes.tags()));
        }
        java.util.UUID previousPhoto = event.getMeetingPointPhotoMediaId();
        boolean photoChanges = changes.has("meetingPointPhotoMediaId")
                && !Objects.equals(previousPhoto, changes.meetingPointPhotoMediaId());
        if (photoChanges) {
            // Resending the photo it has is no change: a captain may edit a signed event whose photo another one uploaded
            MediaReferenceService.Linked photo = mediaReferences.link(changes.meetingPointPhotoMediaId(), null,
                    MediaPurpose.EVENT_IMAGE, user.getId(), null);
            event.setMeetingPointPhotoMediaId(photo.mediaId());
            event.setMeetingPointPhotoUrl(photo.url());
        }
        if (changes.has("visibility")) {
            // T95: chosen for this event, or (null) following the setting of its community or organizer again
            EventVisibility setting = settingOf(event.getCommunity(), event.getOrganizer());
            EventVisibility chosen = changes.visibility() == null ? setting : changes.visibility();
            event.setVisibility(chosen);
            event.setVisibilityCustom(chosen != setting);
        }

        boolean draft = event.getStatus() == EventStatus.DRAFT;
        if (!draft) {
            // T57b: a published event keeps what it needs; only what this change touches is checked, so the ones published
            // before T57a (without terrain, say) can still be edited
            requireNotCleared(event, changes);
        }
        // Flush here so a concurrent edit fails as a 409 inside this request (@Version)
        eventRepository.saveAndFlush(event);
        if (photoChanges && previousPhoto != null) {
            mediaCleanup.deleteIfUnreferenced(previousPhoto, null);
        }
        if (!draft && !changedFields.isEmpty()) {
            eventChat.eventUpdated(event, user.getId(), changedFields);
        }
        if (changedFields.contains("startsAt")) {
            // The reminders of the new date are still to be sent, and «¿Fuiste?» is asked again after it (T79a)
            eventRepository.resetReminders(eventId);
            if (eventRepository.resetCelebration(eventId) > 0 || event.getCelebratedAt() != null) {
                entityManager.refresh(event); // celebratedAt is not written by saving the entity
            }
        }
        if (changes.has("title") && !draft) {
            eventChat.syncProfile(event);
        }
        // More places, or no limit any more: the waitlist moves up
        if (!draft && capacityChanges && previousCapacity != null
                && (changes.capacity() == null || changes.capacity() > previousCapacity)) {
            promoteFromWaitlist(event);
            entityManager.refresh(event);
        }
        return draft ? List.of() : changedFields;
    }

    /** What an attendee plans around (T18): when and where. Everything else changing does not notify anyone. */
    private static List<String> changedNotifiableFields(Event event, Instant startsAt, String timezone, UpdateEventDto changes) {
        List<String> changed = new java.util.ArrayList<>();
        if (!Objects.equals(event.getStartsAt(), startsAt)) changed.add("startsAt");
        if (!Objects.equals(event.getTimezone(), timezone)) changed.add("timezone");
        if (changes.has("city") && !Objects.equals(event.getCity(), changes.city())) changed.add("city");
        boolean meetingPointChanged = (changes.has("meetingPointName") && !Objects.equals(event.getMeetingPointName(), changes.meetingPointName()))
                || (changes.has("latitude") && !Objects.equals(event.getLatitude(), changes.latitude()))
                || (changes.has("longitude") && !Objects.equals(event.getLongitude(), changes.longitude()));
        if (meetingPointChanged) changed.add("meetingPoint");
        return changed;
    }

    /** T94 (D-075): who sees a new event: the setting of its community, or of its organizer outside one. */
    private static EventVisibility settingOf(Community community, UserAccount organizer) {
        if (community != null) {
            return community.getEventVisibility();
        }
        UserProfile profile = organizer.getProfile();
        return profile != null ? profile.getEventVisibility() : EventVisibility.PUBLIC;
    }

    /** In a community: everyone or its members; on her own: everyone, her followers or her friends. */
    private static void requireValidVisibility(Community community, EventVisibility visibility) {
        if (community != null ? visibility.isPersonal() : visibility == EventVisibility.COMMUNITY) {
            throw new BadRequestException(community != null
                    ? "Una quedada solo para amigas o seguidoras no puede ser de una comunidad"
                    : "Un evento solo para miembros necesita una comunidad");
        }
    }

    /**
     * T95 (D-076): she may choose who sees her event, wider or narrower than her setting. Opening an event of a community
     * whose events are for its members is up to its captains, not to any member.
     */
    private void requireMayChoose(Community community, UserAccount user, EventVisibility visibility) {
        if (community != null && visibility == EventVisibility.PUBLIC && !mayOpen(community, user)) {
            throw new ForbiddenException("Solo las capitanas pueden abrir a todas una quedada de esta comunidad");
        }
    }

    /**
     * T95: the visibilities she may choose for it: on her own, everyone, her followers or her friends; in a community,
     * everyone or its members, but opening one of a members-only community only for its captains.
     */
    private List<EventVisibility> visibilityChoices(Event event, UserAccount user) {
        Community community = event.getCommunity();
        if (community == null) {
            return List.of(EventVisibility.PUBLIC, EventVisibility.FOLLOWERS, EventVisibility.FRIENDS);
        }
        return mayOpen(community, user) ? List.of(EventVisibility.PUBLIC, EventVisibility.COMMUNITY) : List.of(EventVisibility.COMMUNITY);
    }

    /** Opening an event to everyone: free if its events are public; with members-only, its captains, or any member if it allows it. */
    private boolean mayOpen(Community community, UserAccount user) {
        return community.getEventVisibility() != EventVisibility.COMMUNITY || community.isMembersOpenEvents()
                || isCommunityStaff(community.getId(), user.getId());
    }

    private static Object valueOf(UpdateEventDto changes, String field) {
        return switch (field) {
            case "title" -> changes.title();
            case "type" -> changes.type();
            case "startsAt" -> changes.startsAt();
            default -> changes.timezone();
        };
    }

    /** Idempotent: cancelling a cancelled event returns it as it is. */
    @Transactional
    public EventDetailsDto cancel(UUID eventPublicId, String reason, UserAccount user) {
        Event event = findVisible(eventPublicId, user);
        Long eventId = event.getId();
        if (!canEdit(event, user)) {
            throw new ForbiddenException("Solo la organizadora o la moderación de la comunidad pueden cancelar el evento");
        }
        if (statusAt(event, Instant.now()) == EventStatus.FINISHED) {
            throw new ConflictException("La quedada ya ha terminado");
        }
        if (event.getStatus() != EventStatus.CANCELLED) {
            boolean emptyDraft = isEmptyDraft(event);
            event.setStatus(EventStatus.CANCELLED);
            event.setCancelledAt(Instant.now());
            event.setCancelReason(reason == null || reason.isBlank() ? null : reason.strip());
            eventRepository.saveAndFlush(event);
            eventPublisher.publishEvent(new EventCancelled(event.getId(), event.getCancelReason(), user.getId()));
            if (!emptyDraft) {
                eventChat.eventCancelled(event, user.getId());
            }
        }
        return toDetails(event, user, attendeeRepository.findStatus(eventId, user.getId()).orElse(null));
    }

    /**
     * Cancellation by the moderation panel (T23c), after its permission check. Same effects as the organizer cancelling it;
     * false if it was already cancelled or does not exist.
     */
    @Transactional
    public boolean cancelForModeration(Long eventId) {
        // T80a: an occurrence taken down takes its series with it, or the job would publish the same text again next week
        Event event = eventRepository.findById(eventId).orElse(null);
        if (event != null && event.getSeries() != null) {
            endSeries(event.getSeries().getId(), "Retirada por la moderación", event.getOrganizer().getId(), Instant.now());
        }
        return cancelBySystem(eventId, "Retirada por la moderación");
    }

    /**
     * Account deletion (T24c), inside the purge transaction: the events she organizes that are not over are cancelled (the
     * attendees are told, as with any cancellation) and she leaves the ones she attends, which frees her place for the
     * waitlist. Finished events keep their history.
     */
    @Transactional
    public void closeEventsOfDeletedAccount(Long userId) {
        Instant now = Instant.now();
        Instant defaultEndCutoff = now.minus(DEFAULT_DURATION);
        // T80a: her series first, so the people in them are told once per series and not once per occurrence. Every lock
        // up front and in id order (see lockSeries)
        List<Long> own = seriesRepository.findActiveIdsOrganizedBy(userId);
        lockSeries(concat(own, seriesRepository.findIdsWithMember(userId)));
        for (Long seriesId : own) {
            endSeries(seriesId, "La organizadora ha eliminado su cuenta", userId, now);
        }
        seriesRepository.removeMemberEverywhere(userId);
        for (Long eventId : eventRepository.findOpenIdsOrganizedBy(userId, now, defaultEndCutoff)) {
            cancelBySystem(eventId, "La organizadora ha eliminado su cuenta");
        }
        leaveOpenEvents(userId, now, defaultEndCutoff);
    }

    /**
     * BUG-193: suspended, or she asked to delete her account, she leaves the open events she goes to, waits for or might go
     * to, so the places and the count match the attendees everybody sees (active accounts only). The waitlist moves up.
     * Getting the account back gives nothing back (like unblocking): she joins again if there is room. The events she
     * organizes are hidden meanwhile (BUG-192, T24c), not touched. Her series stay: no occurrence takes her while she is
     * not active ({@link #enrolSeriesMember}); their locks first, so one being made right now is found below.
     */
    @EventListener
    @Transactional
    public void onAccountDeactivated(AccountDeactivated deactivated) {
        Instant now = Instant.now();
        lockSeries(seriesRepository.findIdsWithMember(deactivated.userId()));
        leaveOpenEvents(deactivated.userId(), now, now.minus(DEFAULT_DURATION));
    }

    // She leaves the events not over that she attends, waits for or might go to (not her own). Each event locked in turn.
    private void leaveOpenEvents(Long userId, Instant now, Instant defaultEndCutoff) {
        for (Long eventId : attendeeRepository.findOpenEventIdsOf(userId, now, defaultEndCutoff)) {
            eventRepository.lockById(eventId);
            Event event = eventRepository.findById(eventId).orElse(null);
            if (event == null) {
                continue;
            }
            entityManager.refresh(event);
            EventAttendee attendee = attendeeRepository.findByEventIdAndUserId(eventId, userId)
                    .filter(a -> a.getStatus() != AttendeeStatus.CANCELLED).orElse(null);
            if (attendee != null && isOpen(statusAt(event, Instant.now()))) {
                cancelAttendance(event, attendee, "LEFT");
            }
        }
    }

    /**
     * A block between two people (BUG-130, D-038.3): when one organizes an event and the other goes or waits, she leaves the
     * event chat; if the event is not over her place is also cancelled (the next on the waitlist moves up). Over or cancelled
     * events keep her row (history) but not the chat, which stays readable for days. Community staff keep everything, as they
     * keep access to the event (D-026). Runs in the blocking transaction; unblocking gives nothing back. Between two attendees
     * nothing changes (D-022.6). The chat is left with the neutral reason LEFT: the blocked one must not learn about the block.
     */
    @EventListener
    @Transactional
    public void onUserBlocked(UserBlocked blocked) {
        Instant now = Instant.now();
        // T80a: out of the series the other organizes too. Their locks first, so an occurrence the daily job is making
        // right now is committed (and found below) before her places are looked for
        lockSeries(seriesRepository.findIdsBetween(blocked.blockerId(), blocked.blockedId()));
        seriesRepository.removeMembersBetween(blocked.blockerId(), blocked.blockedId());
        for (Object[] row : attendeeRepository.findPlacesBetween(blocked.blockerId(), blocked.blockedId())) {
            Long eventId = (Long) row[0];
            Long attendeeId = (Long) row[1];
            eventRepository.lockById(eventId);
            Event event = eventRepository.findById(eventId).orElse(null);
            if (event == null) {
                continue;
            }
            entityManager.refresh(event);
            EventAttendee attendee = attendeeRepository.findByEventIdAndUserId(eventId, attendeeId)
                    .filter(a -> a.getStatus() != AttendeeStatus.CANCELLED).orElse(null);
            boolean staff = event.getCommunity() != null && isCommunityStaff(event.getCommunity().getId(), attendeeId);
            if (attendee == null || staff) {
                continue;
            }
            if (isOpen(statusAt(event, now))) {
                // T87a: a host who leaves this way is not announced, its timing would give the block away (D-022.6)
                cancelAttendance(event, attendee, "LEFT", false);
            } else {
                eventChat.removeAttendee(eventId, attendeeId, "LEFT");
            }
        }
    }

    private boolean cancelBySystem(Long eventId, String reason) {
        Event event = eventRepository.findById(eventId).orElse(null);
        if (event == null || event.getStatus() == EventStatus.CANCELLED) {
            return false;
        }
        boolean emptyDraft = isEmptyDraft(event);
        event.setStatus(EventStatus.CANCELLED);
        event.setCancelledAt(Instant.now());
        event.setCancelReason(reason);
        eventRepository.saveAndFlush(event);
        // The organizer figures as the actor: the identity of the moderation never reaches the attendees
        Long organizerId = event.getOrganizer().getId();
        eventPublisher.publishEvent(new EventCancelled(event.getId(), event.getCancelReason(), organizerId));
        if (!emptyDraft) {
            eventChat.eventCancelled(event, organizerId);
        }
        return true;
    }

    /**
     * Joins the event (T15b): GOING if there is a free place, otherwise WAITLIST at the end. Idempotent: joining
     * again returns the current status. Everything runs with the event row locked, so places are never exceeded
     * and waitlist positions stay 1..n without gaps, however many people join at once.
     */
    @Transactional
    public EventDetailsDto join(UUID eventPublicId, UserAccount user) {
        return join(eventPublicId, user, null);
    }

    /** {@link #join(UUID, UserAccount)}, measured with where she came from (T69a). */
    @Transactional
    public EventDetailsDto join(UUID eventPublicId, UserAccount user, EventOrigin origin) {
        Event event = findJoinable(eventPublicId, user);
        Long eventId = event.getId();
        // Same lock a block takes first (BlockService.block): a join and a block between her and the organizer run in
        // sequence, so a place cannot appear after the block already looked for places to cancel (BUG-130)
        if (!event.getOrganizer().getId().equals(user.getId())) {
            blockService.lockPair(user.getId(), event.getOrganizer().getId());
        }
        lockMembership(event, user);
        lockAndRefresh(event);
        // Again with the locks held: an expulsion that committed meanwhile wins (BUG-074, BUG-160)
        requireNotBanned(event, user);
        if (!eventRepository.canView(eventId, user.getId()) || isBlockedFromEvent(event, user)) {
            throw new NotFoundException("Evento no encontrado");
        }
        requireOpen(event);

        EventAttendee attendee = enrol(event, user.getId());
        if (attendee == null) {
            return toDetails(event, user, attendeeRepository.findStatus(eventId, user.getId()).orElse(null));
        }
        joined(event, user.getId(), attendee.getStatus(), true, origin);
        return toDetails(event, user, attendee.getStatus());
    }

    /**
     * Puts her in the event, going if there is a free place or at the end of the waitlist, and in its chat when going. The
     * caller holds the event lock and has checked she may join. Null when she is already in (going or waiting); from
     * «Puede que sí» (T62a) she joins like anybody else.
     */
    EventAttendee enrol(Event event, Long userId) {
        Long eventId = event.getId();
        Optional<EventAttendee> current = attendeeRepository.findByEventIdAndUserId(eventId, userId);
        if (current.isPresent() && current.get().getStatus() != AttendeeStatus.CANCELLED
                && current.get().getStatus() != AttendeeStatus.MAYBE) {
            return null;
        }
        EventAttendee attendee = current.orElseGet(() ->
                new EventAttendee(event, userAccountRepository.getReferenceById(userId), AttendeeStatus.GOING));
        // A cancelled row being reused: she arrives now, not when she first joined (BUG-127)
        current.ifPresent(reused -> reused.setJoinedAt(Instant.now()));
        if (hasFreePlace(event)) {
            attendee.setStatus(AttendeeStatus.GOING);
            attendee.setWaitlistPosition(null);
            eventRepository.addToAttendeeCount(eventId, 1);
        } else {
            attendee.setStatus(AttendeeStatus.WAITLIST);
            attendee.setWaitlistPosition(attendeeRepository.maxWaitlistPosition(eventId, AttendeeStatus.WAITLIST) + 1);
        }
        attendeeRepository.saveAndFlush(attendee);
        if (attendee.getStatus() == AttendeeStatus.GOING) {
            eventChat.addAttendee(eventId, userId);
        }
        entityManager.refresh(event);
        return attendee;
    }

    /**
     * After {@link #enrol}: the organizer is told (once for a whole series, T80a), and with her if it is her first event
     * (T87a), and the change is measured.
     */
    void joined(Event event, Long userId, AttendeeStatus status, boolean tellOrganizer, EventOrigin origin) {
        if (tellOrganizer) {
            boolean waitlisted = status == AttendeeStatus.WAITLIST;
            eventPublisher.publishEvent(new EventAttendeeJoined(event.getId(), userId, waitlisted));
            if (!waitlisted) {
                announceIfFirstEvent(event, userId);
            }
        }
        recordAttendance(event, userId, status, origin);
    }

    /**
     * «Puede que sí» (T62a, A-3): she is interested but has not decided. It takes no place and gives no chat; going or waiting
     * before, she gives her place up (the waitlist moves up) and leaves the chat. Idempotent. The organizer goes to her own
     * event. Same checks and locks as {@link #join}. The organizer is not told: it is not a commitment.
     */
    @Transactional
    public EventDetailsDto maybe(UUID eventPublicId, UserAccount user) {
        return maybe(eventPublicId, user, null);
    }

    /** {@link #maybe(UUID, UserAccount)}, measured with where she came from (T69a). */
    @Transactional
    public EventDetailsDto maybe(UUID eventPublicId, UserAccount user, EventOrigin origin) {
        Event event = findJoinable(eventPublicId, user);
        Long eventId = event.getId();
        if (event.getOrganizer().getId().equals(user.getId())) {
            throw new ConflictException("La organizadora va a su quedada; si no se va a hacer, cancélala");
        }
        blockService.lockPair(user.getId(), event.getOrganizer().getId());
        lockMembership(event, user);
        lockAndRefresh(event);
        requireNotBanned(event, user);
        if (!eventRepository.canView(eventId, user.getId()) || isBlockedFromEvent(event, user)) {
            throw new NotFoundException("Evento no encontrado");
        }
        requireOpen(event);

        Optional<EventAttendee> current = attendeeRepository.findByEventIdAndUserId(eventId, user.getId());
        if (current.isPresent() && current.get().getStatus() == AttendeeStatus.MAYBE) {
            return toDetails(event, user, AttendeeStatus.MAYBE);
        }
        EventAttendee attendee = current.orElseGet(() ->
                new EventAttendee(event, userAccountRepository.getReferenceById(user.getId()), AttendeeStatus.MAYBE));
        if (current.isPresent() && current.get().getStatus() != AttendeeStatus.CANCELLED) {
            // Going or waiting: the place goes back first, as when she leaves
            cancelAttendance(event, attendee, "LEFT");
        }
        current.ifPresent(reused -> reused.setJoinedAt(Instant.now()));
        attendee.setStatus(AttendeeStatus.MAYBE);
        attendee.setWaitlistPosition(null);
        attendeeRepository.saveAndFlush(attendee);
        recordAttendance(event, user.getId(), AttendeeStatus.MAYBE, origin);

        entityManager.refresh(event);
        return toDetails(event, user, AttendeeStatus.MAYBE);
    }

    /**
     * Leaves the event or the waitlist. A free place goes to the first one on the waitlist. Idempotent.
     * The organizer cannot leave her own event: she cancels it. Null when a block hides the event from her (she
     * still leaves; the controller answers 204).
     */
    @Transactional
    public EventDetailsDto leave(UUID eventPublicId, UserAccount user) {
        return leave(eventPublicId, user, null);
    }

    /** {@link #leave(UUID, UserAccount)}, measured with where she came from (T69a). */
    @Transactional
    public EventDetailsDto leave(UUID eventPublicId, UserAccount user, EventOrigin origin) {
        Event event = findViewable(eventPublicId, user);
        Long eventId = event.getId();
        lockAndRefresh(event);

        Optional<EventAttendee> current = attendeeRepository.findByEventIdAndUserId(eventId, user.getId())
                .filter(attendee -> attendee.getStatus() != AttendeeStatus.CANCELLED);
        boolean blocked = isBlockedFromEvent(event, user);
        if (current.isEmpty()) {
            return blocked ? null : toDetails(event, user, attendeeRepository.findStatus(eventId, user.getId()).orElse(null));
        }
        if (event.getOrganizer().getId().equals(user.getId())) {
            throw new ConflictException("La organizadora no puede salir de su evento; si no se va a hacer, cancélalo");
        }
        // BUG-154: in progress she can still leave; once it is over (or «¿Fuiste?» went out) there is nothing to leave
        if (event.getStatus() == EventStatus.SCHEDULED
                && (event.getCelebratedAt() != null || statusAt(event, Instant.now()) == EventStatus.FINISHED)) {
            throw new ConflictException("La quedada ya se ha celebrado");
        }

        cancelAttendance(event, current.get(), "LEFT");
        recordAttendance(event, user.getId(), AttendeeStatus.CANCELLED, origin);

        if (blocked) {
            return null; // the event is hidden from her: she leaves, but gets nothing of it back (BUG-119)
        }
        entityManager.refresh(event);
        return toDetails(event, user, AttendeeStatus.CANCELLED);
    }

    /**
     * She loses her place in every members-only event of the community that has not finished (BUG-074): expelled or
     * out by her own will she must not stay as an attendee, in the chat or in the reminders. Expelled, also in the public
     * ones (BUG-160, D-078): she is out of everything of the community. The places go to the waitlist as in {@link #leave}. Runs in the caller's transaction; nothing re-enrols her if she is readmitted (she joins
     * again by hand). T57a: since any member can create events in the community (D-054), the ones she organizes there and
     * that are hers are cancelled too (the attendees are told): out of the community she could no longer see the members-only
     * ones, and could keep editing the public ones under its listing. The ones signed by the community stay: they belong to
     * it, and only its current staff can edit them.
     */
    @Transactional
    public void withdrawFromCommunityEvents(Long communityId, Long userId, boolean expelled) {
        String reason = expelled ? "REMOVED" : "LEFT";
        Instant now = Instant.now();
        // T80a: her own series there end with her events (one notice per series), and she leaves the others (expelled or
        // by her own will: nothing re-enrols her). Every lock first, in id order, also of the ones signed by the community
        // that she organizes: an occurrence the daily job is making right now is committed (and found below)
        List<Long> own = seriesRepository.findActiveOwnIdsInCommunity(communityId, userId);
        lockSeries(concat(seriesRepository.findIdsOrganizedInCommunity(communityId, userId),
                seriesRepository.findIdsWithMemberInCommunity(userId, communityId)));
        for (Long seriesId : own) {
            endSeries(seriesId, "La organizadora ya no está en la comunidad", userId, now);
        }
        seriesRepository.removeMemberFromCommunity(communityId, userId);
        for (Long eventId : eventRepository.findOpenOwnIdsInCommunity(communityId, userId, now, now.minus(DEFAULT_DURATION))) {
            cancelBySystem(eventId, "La organizadora ya no está en la comunidad");
        }
        for (Long eventId : attendeeRepository.findOpenCommunityEventIds(communityId, userId, expelled)) {
            eventRepository.lockById(eventId);
            Event event = eventRepository.findById(eventId).orElse(null);
            if (event == null) {
                continue;
            }
            entityManager.refresh(event);
            EventAttendee attendee = attendeeRepository.findByEventIdAndUserId(eventId, userId)
                    .filter(a -> a.getStatus() != AttendeeStatus.CANCELLED).orElse(null);
            if (attendee != null && isOpen(statusAt(event, Instant.now()))) {
                cancelAttendance(event, attendee, reason);
            }
        }
        if (expelled) {
            // BUG-160: also out of the chats of the ones already over that can still be read (her attendance stays)
            Instant since = now.minus(EventChatService.ARCHIVE_AFTER);
            for (Long eventId : attendeeRepository.findCommunityEventIdsWithLiveChat(communityId, userId, since,
                    since.minus(EventChatService.CHAT_DEFAULT_DURATION))) {
                eventChat.removeAttendee(eventId, userId, reason);
            }
        }
    }

    /**
     * BUG-152 (Yago, 2026-12-07): the community is being deleted, in the caller's transaction and under its row lock. Its
     * events that are not over are cancelled, and the people going are told as with any cancellation. The past ones stay
     * as they are, in the hidden community.
     */
    @Transactional
    public void releaseCommunityEvents(Long communityId) {
        Instant now = Instant.now();
        for (Long seriesId : seriesRepository.findActiveIdsInCommunity(communityId)) {
            Long organizerId = seriesRepository.findById(seriesId).map(series -> series.getOrganizer().getId()).orElse(null);
            endSeries(seriesId, "La comunidad se ha borrado", organizerId, now);
        }
        for (Long eventId : eventRepository.findOpenIdsInCommunity(communityId, now, now.minus(DEFAULT_DURATION))) {
            eventRepository.lockById(eventId);
            cancelBySystem(eventId, "La comunidad se ha borrado");
        }
    }

    // ---- T80a (D-065): series ----

    private static List<Long> concat(List<Long> a, List<Long> b) {
        List<Long> all = new ArrayList<>(a);
        all.addAll(b);
        return all;
    }

    /** Series row locks, in id order: every path takes them before any event lock and with no block or member lock after. */
    void lockSeries(List<Long> seriesIds) {
        seriesIds.stream().distinct().sorted().forEach(seriesRepository::lockById);
    }

    /**
     * Cancels a series and its occurrences still to start, under its lock; idempotent. Everybody in them is told once
     * ({@link EventSeriesCancelled}), not once per occurrence; each chat gets its message. The one under way, if any,
     * stays. {@code actorId}: who cancels it, or its organizer when it is the system. Returns the occurrences cancelled.
     */
    List<Long> endSeries(Long seriesId, String reason, Long actorId, Instant now) {
        seriesRepository.lockById(seriesId);
        EventSeries series = seriesRepository.findById(seriesId).orElse(null);
        if (series == null) {
            return List.of();
        }
        entityManager.refresh(series);
        if (!series.isActive()) {
            return List.of();
        }
        series.setCancelledAt(now);
        seriesRepository.saveAndFlush(series);
        List<Long> cancelled = cancelOccurrences(seriesRepository.findUpcomingOccurrenceIds(seriesId, now), reason, actorId);
        if (!cancelled.isEmpty()) {
            eventPublisher.publishEvent(new EventSeriesCancelled(cancelled, reasonOf(reason), actorId));
        }
        return cancelled;
    }

    private static String reasonOf(String reason) {
        return reason == null || reason.isBlank() ? null : reason.strip();
    }

    /** Cancels these occurrences without telling anyone (the caller does it once); returns the ones it cancelled. */
    List<Long> cancelOccurrences(List<Long> eventIds, String reason, Long actorId) {
        List<Long> cancelled = new ArrayList<>();
        for (Long eventId : eventIds) {
            Event event = lockOccurrence(eventId);
            if (event == null || event.getStatus() != EventStatus.SCHEDULED) {
                continue;
            }
            event.setStatus(EventStatus.CANCELLED);
            event.setCancelledAt(Instant.now());
            event.setCancelReason(reasonOf(reason));
            eventRepository.saveAndFlush(event);
            eventChat.eventCancelled(event, actorId);
            cancelled.add(eventId);
        }
        return cancelled;
    }

    /** The event with its row locked and read again, or null if it does not exist. */
    Event lockOccurrence(Long eventId) {
        eventRepository.lockById(eventId);
        Event event = eventRepository.findById(eventId).orElse(null);
        if (event != null) {
            entityManager.refresh(event);
        }
        return event;
    }

    /**
     * A new occurrence of a series, published as if its organizer created it by hand now: the template, the date of the
     * index, who sees it from the current setting unless chosen for the series (T94/T95), the organizer going, its chat
     * and {@code quedada_publicada}. Not announced to the community: the series was, once. The caller holds the series
     * lock and has checked the organizer may still create it.
     */
    Event createOccurrence(EventSeries series, int index) {
        SeriesTemplate template = series.getTemplate();
        Event event = new Event();
        template.applyTo(event);
        event.setTags(tagService.resolveStillActive(template.tags()));
        Instant startsAt = series.startOf(index);
        event.setStartsAt(startsAt);
        event.setEndsAt(template.durationMin() == null ? null : startsAt.plus(Duration.ofMinutes(template.durationMin())));
        event.setTimezone(series.getTimezone());
        event.setCommunity(series.getCommunity());
        event.setHostedByCommunity(series.isHostedByCommunity());
        UserAccount organizer = series.getOrganizer();
        EventVisibility setting = settingOf(series.getCommunity(), organizer);
        EventVisibility chosen = template.visibilityCustom() && template.visibility() != null ? template.visibility() : setting;
        if (chosen == EventVisibility.PUBLIC && series.getCommunity() != null && !mayOpen(series.getCommunity(), organizer)) {
            // Opened to everyone when she could; not any more (demoted, or the community closed it): its setting (T95)
            chosen = setting;
        }
        event.setVisibility(chosen);
        event.setVisibilityCustom(chosen != setting);
        event.setStatus(EventStatus.SCHEDULED);
        event.setOrganizer(organizer);
        event.setAttendeeCount(1);
        event.setSeries(series);
        event.setSeriesIndex(index);
        if (template.meetingPointPhotoMediaId() != null) {
            // T80b: the photo of the template, if it still exists (deleted with its owner's account, or as an orphan once
            // no event had it); share-locked like a link, so the orphan cleanup cannot delete it before this commits
            mediaRepository.findByIdForShare(template.meetingPointPhotoMediaId()).ifPresent(photo -> {
                event.setMeetingPointPhotoMediaId(photo.getId());
                event.setMeetingPointPhotoUrl(template.meetingPointPhotoUrl());
            });
        }
        Event saved = eventRepository.saveAndFlush(event);
        attendeeRepository.saveAndFlush(new EventAttendee(saved, organizer, AttendeeStatus.GOING));
        eventChat.ensureChat(saved.getId());
        recordPublished(saved, organizer.getId());
        return saved;
    }

    /**
     * T80b: the host of the series in one of its occurrences, as {@link #setHost} would leave it: the organizer, or someone
     * going to it (a member of the series, once enrolled). Null takes the host out. Someone not going (on the waitlist,
     * out of this one) leaves it as it is. The caller holds the lock of the occurrence (or just made it). Returns whether
     * it changed.
     */
    boolean applySeriesHost(Event event, Long hostId) {
        Long current = event.getHost() == null ? null : event.getHost().getId();
        if (Objects.equals(current, hostId)) {
            return false;
        }
        if (hostId != null && !hostId.equals(event.getOrganizer().getId())
                && attendeeRepository.findStatus(event.getId(), hostId).orElse(null) != AttendeeStatus.GOING) {
            return false;
        }
        event.setHost(hostId == null ? null : userAccountRepository.getReferenceById(hostId));
        eventRepository.saveAndFlush(event);
        return true;
    }

    /**
     * T80b: who will be the host of a series, chosen by whoever can edit it: its organizer, or a member of the series
     * (she goes to every occurrence); visible and without a block with whoever chooses nor with the organizer, as in
     * {@link #setHost}. Null or blank: no host. Anyone else is the same 404.
     */
    Long seriesHostId(EventSeries series, String username, UserAccount user) {
        if (username == null || username.isBlank()) {
            return null;
        }
        Long organizerId = series.getOrganizer().getId();
        return userAccountRepository.findVisibleByUsernameIgnoreCase(username.strip())
                .filter(u -> u.getId().equals(user.getId()) || !blockService.isBlockedEitherWay(user.getId(), u.getId()))
                .filter(u -> u.getId().equals(organizerId) || !blockService.isBlockedEitherWay(organizerId, u.getId()))
                .filter(u -> u.getId().equals(organizerId) || seriesRepository.isMember(series.getId(), u.getId()))
                .map(UserAccount::getId)
                .orElseThrow(() -> new NotFoundException("Solo puede ser anfitriona la organizadora o alguien apuntada a la serie"));
    }

    /**
     * A member of the series into one of its new occurrences, only if she could join it by hand now: an active account,
     * no block with its organizer, not expelled from its community and allowed to see it. Nobody is told (the organizer
     * was when she joined the series). The caller holds the series lock; no block or member lock is taken here (see
     * {@link #lockSeries}): a block or an expulsion waits for the series and then finds this occurrence.
     */
    void enrolSeriesMember(Event event, Long userId) {
        UserAccount member = userAccountRepository.findById(userId).orElse(null);
        if (member == null || member.isDeactivated() || member.isSuspended() || userId.equals(event.getOrganizer().getId())
                || isBlockedFromEvent(event, member) || !eventRepository.canView(event.getId(), userId)) {
            return;
        }
        EventAttendee attendee = enrol(event, userId);
        if (attendee != null) {
            joined(event, userId, attendee.getStatus(), false, null);
        }
    }

    /** She leaves this occurrence if she is in it (the caller holds its lock); measured like {@link #leave}. */
    boolean leaveOccurrence(Event event, Long userId) {
        EventAttendee attendee = attendeeRepository.findByEventIdAndUserId(event.getId(), userId)
                .filter(a -> a.getStatus() != AttendeeStatus.CANCELLED).orElse(null);
        if (attendee == null || event.getOrganizer().getId().equals(userId)) {
            return false;
        }
        cancelAttendance(event, attendee, "LEFT");
        recordAttendance(event, userId, AttendeeStatus.CANCELLED, null);
        return true;
    }

    /** The detail of an event as she sees it, after a change made by the series (T80a). */
    EventDetailsDto details(Event event, UserAccount user) {
        entityManager.refresh(event);
        return toDetails(event, user, attendeeRepository.findStatus(event.getId(), user.getId()).orElse(null));
    }

    /** T95: the visibility she asks for is possible there and hers to choose (400 / 403). */
    void requireVisibilityChoice(Community community, UserAccount user, EventVisibility visibility) {
        requireValidVisibility(community, visibility);
        requireMayChoose(community, user, visibility);
    }

    /** T94: who sees a new event of this community or organizer by default. */
    static EventVisibility defaultVisibility(Community community, UserAccount organizer) {
        return settingOf(community, organizer);
    }

    /** Whether this organizer could create (and sign, if hosted) an event in this community by hand now (T57a). */
    boolean mayCreateIn(Community community, Long organizerId, boolean hosted) {
        return community == null || (isActiveMember(community.getId(), organizerId)
                && (!hosted || isCommunityStaff(community.getId(), organizerId)));
    }

    // Cancels her attendance (GOING, WAITLIST or MAYBE), frees the place and promotes the waitlist. The caller holds the event lock.
    private void cancelAttendance(Event event, EventAttendee attendee, String chatReason) {
        cancelAttendance(event, attendee, chatReason, true);
    }

    // announceHostLeft false: the host loses the post silently (a block, which must not be noticed)
    private void cancelAttendance(Event event, EventAttendee attendee, String chatReason, boolean announceHostLeft) {
        Long eventId = event.getId();
        AttendeeStatus previous = attendee.getStatus();
        Integer position = attendee.getWaitlistPosition();
        attendee.setStatus(AttendeeStatus.CANCELLED);
        attendee.setWaitlistPosition(null);
        attendeeRepository.saveAndFlush(attendee);

        if (previous == AttendeeStatus.MAYBE) {
            return; // no place and no chat to give back
        }
        if (previous == AttendeeStatus.WAITLIST) {
            attendeeRepository.shiftWaitlistAfter(eventId, position);
        } else {
            eventRepository.addToAttendeeCount(eventId, -1);
            eventChat.removeAttendee(eventId, attendee.getUser().getId(), chatReason);
            entityManager.refresh(event);
            Long userId = attendee.getUser().getId();
            if (event.getHost() != null && event.getHost().getId().equals(userId)) {
                // T87a: no place, no host. The organizer is told so she can choose another
                event.setHost(null);
                eventRepository.saveAndFlush(event);
                if (announceHostLeft) {
                    eventPublisher.publishEvent(new EventHostLeft(eventId, userId, event.getOrganizer().getId()));
                }
            }
            // BUG-154: once it started, a place freed is of no use: nobody is moved up into an event already under way
            if (event.getStatus() == EventStatus.SCHEDULED && event.getStartsAt().isAfter(Instant.now())) {
                promoteFromWaitlist(event);
            }
        }
    }

    /**
     * «¿Fuiste?» (T79a, D-063): she says whether she went, from the moment it was celebrated and for 7 days, if she was
     * going. A mark of the organizer wins, so it cannot be overwritten (409).
     */
    @Transactional
    public EventDetailsDto markMyAttendance(UUID eventPublicId, boolean attended, UserAccount user) {
        Event event = findVisible(eventPublicId, user);
        requireAttendanceOpen(event);
        EventAttendee attendee = attendeeRepository.findByEventIdAndUserId(event.getId(), user.getId())
                .filter(a -> a.getStatus() == AttendeeStatus.GOING)
                .orElseThrow(() -> new ForbiddenException("Solo pueden contestar las que iban a la quedada"));
        if (attendee.getAttendedSource() == AttendanceSource.ORGANIZER
                || attendeeRepository.markOwnAttendance(event.getId(), user.getId(), attended, Instant.now()) == 0) {
            // Marked by the organizer, or she left in the meantime
            throw new ConflictException("La organizadora ya ha marcado tu asistencia");
        }
        return toDetails(event, user, AttendeeStatus.GOING);
    }

    /**
     * The organizer (or the captains, on an event signed by the community) marks or corrects whether someone in it went,
     * for 7 days from the celebration; her mark wins over the one of the attendee (D-063.2).
     */
    @Transactional
    public void markAttendance(UUID eventPublicId, String username, boolean attended, UserAccount user) {
        Event event = findVisible(eventPublicId, user);
        if (!canManageAttendance(event, user)) {
            throw new ForbiddenException("Solo la organizadora puede marcar quién fue");
        }
        requireAttendanceOpen(event);
        // Only someone going, with a visible account (not leaving, not blocked): anybody else is the same 404
        boolean marked = userAccountRepository.findVisibleByUsernameIgnoreCase(username)
                .filter(u -> u.getId().equals(user.getId()) || !blockService.isBlockedEitherWay(user.getId(), u.getId()))
                .map(u -> attendeeRepository.markAttendanceAsOrganizer(event.getId(), u.getId(), attended, Instant.now()) > 0)
                .orElse(false);
        if (!marked) {
            throw new NotFoundException("No está en esta quedada");
        }
    }

    /**
     * T87a (D-067.1): the organizer chooses the host among the people going, or herself; null leaves it without one.
     * Whoever can edit the event chooses (the captains too, on a signed one). Not on a cancelled or finished event. Someone
     * not going, with a hidden account or blocked either way with whoever chooses is the same 404.
     */
    @Transactional
    public EventDetailsDto setHost(UUID eventPublicId, String username, UserAccount user) {
        limiter.eventEdit(user.getId());
        Event event = findEditable(eventPublicId, user);
        Long eventId = event.getId();
        Long organizerId = event.getOrganizer().getId();
        // Same lock as join and leave: she cannot leave between the check and the save
        lockAndRefresh(event);
        EventStatus status = statusAt(event, Instant.now());
        if (status == EventStatus.CANCELLED || status == EventStatus.FINISHED) {
            throw new ConflictException("La quedada ya no admite cambios de anfitriona");
        }
        if (username == null || username.isBlank()) {
            event.setHost(null);
        } else {
            UserAccount host = userAccountRepository.findVisibleByUsernameIgnoreCase(username.strip())
                    .filter(u -> u.getId().equals(user.getId()) || !blockService.isBlockedEitherWay(user.getId(), u.getId()))
                    // A captain choosing on a signed event: no block with the organizer either
                    .filter(u -> u.getId().equals(organizerId) || !blockService.isBlockedEitherWay(organizerId, u.getId()))
                    .filter(u -> u.getId().equals(organizerId)
                            || attendeeRepository.findStatus(eventId, u.getId()).orElse(null) == AttendeeStatus.GOING)
                    .orElseThrow(() -> new NotFoundException("Solo puede ser anfitriona alguien que va a la quedada"));
            event.setHost(userAccountRepository.getReferenceById(host.getId()));
        }
        eventRepository.saveAndFlush(event);
        return toDetails(event, user, attendeeRepository.findStatus(eventId, user.getId()).orElse(null));
    }

    /**
     * T87a (D-067.1): she just got a place; if it is her first event, the organizer and the host are told. Returns whether
     * it was her first one. The caller holds the lock of the event.
     */
    private boolean announceIfFirstEvent(Event event, Long userId) {
        Long organizerId = event.getOrganizer().getId();
        if (organizerId.equals(userId) || !attendeeRepository.isFirstEvent(userId, event.getId())) {
            return false;
        }
        List<Long> recipients = new ArrayList<>(List.of(organizerId));
        UserAccount host = event.getHost();
        if (host != null && !recipients.contains(host.getId())) {
            recipients.add(host.getId());
        }
        eventPublisher.publishEvent(new FirstTimerJoined(event.getId(), userId, List.copyOf(recipients)));
        return true;
    }

    static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    /** Celebrated (the question went out), not cancelled, and within the 7 days after it. */
    private static void requireAttendanceOpen(Event event) {
        if (!isAttendanceOpen(event, Instant.now())) {
            throw new ConflictException(event.getCelebratedAt() == null
                    ? "La quedada todavía no se ha celebrado"
                    : "Ya no se puede cambiar la asistencia");
        }
    }

    static boolean isAttendanceOpen(Event event, Instant now) {
        return event.getCelebratedAt() != null && event.getStatus() != EventStatus.CANCELLED
                && now.isBefore(event.getCelebratedAt().plus(ATTENDANCE_WINDOW));
    }

    /**
     * «Cuántas fueron» is not public (Yago, #414): only the organizer, the administration (ADMIN and MODERATOR) and, on an
     * event of a community, its captains (owner and moderators) know it.
     */
    private boolean canSeeAttendedCount(Event event, UserAccount user) {
        return event.getOrganizer().getId().equals(user.getId())
                || user.getRole() == UserAccountRole.ADMIN || user.getRole() == UserAccountRole.MODERATOR
                || (event.getCommunity() != null && isCommunityStaff(event.getCommunity().getId(), user.getId()));
    }

    /** Who sees and marks who went: the organizer, or the captains on an event signed by the community (D-063.2). */
    boolean canManageAttendance(Event event, UserAccount user) {
        if (event.isHostedByCommunity()) {
            return event.getCommunity() != null && isCommunityStaff(event.getCommunity().getId(), user.getId());
        }
        return event.getOrganizer().getId().equals(user.getId());
    }

    /**
     * Attendees by status (GOING by default): GOING in order of arrival, WAITLIST by position, only for the organizer (D-038.4).
     * MAYBE (T62a) in order of arrival, with the same visibility of names as GOING.
     * Blocks hide each other (BUG-069).
     */
    @Transactional(readOnly = true)
    public Page<EventAttendeeDto> getAttendees(UUID eventPublicId, AttendeeStatus status, UserAccount user, Pageable pageable) {
        Event event = findVisible(eventPublicId, user);
        Long eventId = event.getId();
        if (status == AttendeeStatus.CANCELLED) {
            // Those who left or were removed are not public (BUG-120)
            throw new BadRequestException("Solo se pueden listar las asistentes confirmadas, las que puede que vayan o la lista de espera");
        }
        Pageable page = PageRequest.of(pageable.getPageNumber(), Math.min(pageable.getPageSize(), MAX_PAGE));
        if (status == AttendeeStatus.WAITLIST && !eventRepository.findOrganizerId(eventId).map(user.getId()::equals).orElse(false)) {
            // Names and order of the waitlist are only for the organizer; everybody else gets nothing (D-038.4)
            return Page.empty(page);
        }
        Page<EventAttendeeDto> attendees = attendeeRepository.findAttendees(eventId, status == null ? AttendeeStatus.GOING : status, user.getId(), page);
        // T79a: who went and who did not is only for whoever marks it; everybody else gets the count in the detail
        return canManageAttendance(event, user) ? attendees : attendees.map(EventAttendeeDto::withoutAttendance);
    }

    // Fills the free places with the first ones on the waitlist. The caller holds the lock of the event.
    private void promoteFromWaitlist(Event event) {
        while (hasFreePlace(event)) {
            List<EventAttendee> next = attendeeRepository.findWaitlist(event.getId(), Limit.of(1));
            if (next.isEmpty()) {
                return;
            }
            EventAttendee promoted = next.get(0);
            int position = promoted.getWaitlistPosition();
            promoted.setStatus(AttendeeStatus.GOING);
            promoted.setWaitlistPosition(null);
            attendeeRepository.saveAndFlush(promoted);
            attendeeRepository.shiftWaitlistAfter(event.getId(), position);
            eventRepository.addToAttendeeCount(event.getId(), 1);
            entityManager.refresh(event);
            eventPublisher.publishEvent(new AttendeePromoted(event.getId(), promoted.getUser().getId()));
            announceIfFirstEvent(event, promoted.getUser().getId());
            eventChat.addAttendee(event.getId(), promoted.getUser().getId());
        }
    }

    private boolean hasFreePlace(Event event) {
        return event.getCapacity() == null || event.getAttendeeCount() < event.getCapacity();
    }

    private void lockAndRefresh(Event event) {
        eventRepository.lockById(event.getId());
        // What other transactions committed before we got the lock (places, capacity)
        entityManager.refresh(event);
    }

    private static void requireOpen(Event event) {
        EventStatus status = statusAt(event, Instant.now());
        if (status == EventStatus.DRAFT) {
            throw new ConflictException("La quedada aún no está publicada");
        }
        if (status == EventStatus.CANCELLED) {
            throw new ConflictException("El evento está cancelado");
        }
        if (status == EventStatus.FINISHED || !event.getStartsAt().isAfter(Instant.now())) {
            throw new ConflictException("El evento ya ha empezado");
        }
    }

    /** The event if the user may see it (visibility and blocks, D-022); else the 404 of a missing one. */
    public Event findVisible(UUID eventPublicId, UserAccount user) {
        Event event = findViewable(eventPublicId, user);
        if (isBlockedFromEvent(event, user)) {
            throw new NotFoundException("Evento no encontrado");
        }
        return event;
    }

    /** Like {@link #findVisible} but ignoring blocks: leaving a place must stay possible after a block (BUG-119). */
    Event findViewable(UUID eventPublicId, UserAccount user) {
        Event event = eventRepository.findByPublicId(eventPublicId)
                .orElseThrow(() -> new NotFoundException("Evento no encontrado"));
        if (!canView(event, user)) {
            throw new NotFoundException("Evento no encontrado");
        }
        return event;
    }

    /**
     * Like {@link #findVisible}, but an expelled member gets a 403 (BUG-160, D-078) instead of the 404, as when she asks to
     * join the community again (BUG-067): only for an event she would see if she had not been expelled.
     */
    Event findJoinable(UUID eventPublicId, UserAccount user) {
        Event event = eventRepository.findByPublicId(eventPublicId)
                .filter(found -> canViewIgnoringBan(found, user) && !isBlockedFromEvent(found, user))
                .orElseThrow(() -> new NotFoundException("Evento no encontrado"));
        requireNotBanned(event, user);
        return event;
    }

    /** Her member row of the event's community locked FOR SHARE before the event lock, so a join and an expulsion do not interleave (BUG-160). */
    void lockMembership(Event event, UserAccount user) {
        if (event.getCommunity() != null) {
            communityMemberRepository.lockStatusForShare(event.getCommunity().getId(), user.getId());
        }
    }

    void requireNotBanned(Event event, UserAccount user) {
        if (isBannedFrom(event, user)) {
            throw new ForbiddenException("No puedes apuntarte a las quedadas de esta comunidad");
        }
    }

    /**
     * A block in either direction between her and the organizer hides the event (D-022, as in the listings). The
     * moderation of the event's community keeps access (D-026); moderating is not undone by a personal block.
     */
    boolean isBlockedFromEvent(Event event, UserAccount user) {
        Long organizerId = event.getOrganizer().getId();
        if (organizerId.equals(user.getId()) || !blockService.isBlockedEitherWay(user.getId(), organizerId)) {
            return false;
        }
        return event.getCommunity() == null || !isCommunityStaff(event.getCommunity().getId(), user.getId());
    }

    private Event findEditable(UUID eventPublicId, UserAccount user) {
        Event event = findVisible(eventPublicId, user);
        if (!canEdit(event, user)) {
            throw new ForbiddenException("Solo la organizadora o la moderación de la comunidad pueden editar el evento");
        }
        if (event.getStatus() == EventStatus.CANCELLED) {
            throw new ConflictException("No se puede editar un evento cancelado");
        }
        if (statusAt(event, Instant.now()) == EventStatus.FINISHED) {
            throw new ConflictException("La quedada ya ha terminado");
        }
        return event;
    }

    /** BUG-160 (D-078): expelled from its community, she sees none of its events, the public ones included. */
    private boolean canView(Event event, UserAccount user) {
        return canViewIgnoringBan(event, user) && !isBannedFrom(event, user);
    }

    private boolean canViewIgnoringBan(Event event, UserAccount user) {
        if (event.getOrganizer().getDeletionRequestedAt() != null) {
            return false; // T24c: her organizer asked to delete the account
        }
        if (event.getOrganizer().isSuspended()) {
            return false; // BUG-192: nor while her organizer is suspended (as the public link)
        }
        if (event.getStatus() == EventStatus.DRAFT) {
            return canSeeDraft(event, user);
        }
        if (event.getVisibility() == EventVisibility.PUBLIC
                || (event.getCommunity() == null && event.getOrganizer().getId().equals(user.getId()))) {
            return true;
        }
        if (isInside(event, user)) {
            return true; // T94: also a members-only one that was public when she joined (the setting of the community changed)
        }
        if (event.getVisibility() == EventVisibility.FRIENDS) {
            return areFriends(event.getOrganizer().getId(), user.getId());
        }
        if (event.getVisibility() == EventVisibility.FOLLOWERS) {
            return followRepository.existsByFollowerIdAndFollowingId(user.getId(), event.getOrganizer().getId());
        }
        return communityMemberRepository.findByCommunityIdAndUserAccountId(event.getCommunity().getId(), user.getId())
                .filter(member -> member.getStatus() != MemberStatus.BANNED)
                .isPresent();
    }

    /**
     * Already in it (going, waiting or maybe): she keeps seeing it even if they stop following each other (T72), or if the
     * community closed its events to members after she joined (T94).
     */
    private boolean isInside(Event event, UserAccount user) {
        return attendeeRepository.findStatus(event.getId(), user.getId())
                .filter(status -> status != AttendeeStatus.CANCELLED).isPresent();
    }

    /**
     * Expelled from the community of the event (BUG-074, BUG-160). A scalar query, so it is read again from the database
     * after the lock, not from a member entity loaded earlier in the transaction.
     */
    private boolean isBannedFrom(Event event, UserAccount user) {
        return event.getCommunity() != null
                && communityMemberRepository.findStatus(event.getCommunity().getId(), user.getId())
                        .filter(status -> status == MemberStatus.BANNED).isPresent();
    }

    /** T72 (D-059): friends follow each other; a pending request (FollowRequest) is not a follow. */
    private boolean areFriends(Long a, Long b) {
        return followRepository.existsByFollowerIdAndFollowingId(a, b)
                && followRepository.existsByFollowerIdAndFollowingId(b, a);
    }

    /**
     * A draft (T57b): whoever can edit it, as long as she is still allowed in (an expelled member does not keep her
     * community drafts), and the people already in it when it went back to draft (V47), who can read it and leave.
     */
    private boolean canSeeDraft(Event event, UserAccount user) {
        if (canPublish(event, user)) {
            return true;
        }
        if (event.getCommunity() != null && isCommunityStaff(event.getCommunity().getId(), user.getId())) {
            return true; // moderation sees everything of its community (D-026)
        }
        return attendeeRepository.findStatus(event.getId(), user.getId())
                .filter(status -> status != AttendeeStatus.CANCELLED).isPresent();
    }

    /** Who publishes a draft: its organizer (still an active member if it is in a community), or the staff if it is signed by it. */
    private boolean canPublish(Event event, UserAccount user) {
        Community community = event.getCommunity();
        if (event.isHostedByCommunity()) {
            return community != null && isCommunityStaff(community.getId(), user.getId());
        }
        return event.getOrganizer().getId().equals(user.getId())
                && (community == null || isActiveMember(community.getId(), user.getId()));
    }

    // A draft nobody else is in has no chat (T57b): cancelling it must not create one just to say so
    private boolean isEmptyDraft(Event event) {
        return event.getStatus() == EventStatus.DRAFT && event.getAttendeeCount() <= 1
                && attendeeRepository.countWaitlist(event.getId()) == 0;
    }

    private static boolean isOpen(EventStatus status) {
        return status == EventStatus.SCHEDULED || status == EventStatus.DRAFT;
    }

    boolean canEdit(Event event, UserAccount user) {
        boolean staff = event.getCommunity() != null && isCommunityStaff(event.getCommunity().getId(), user.getId());
        // Signed by the community: only its current staff, also when the organizer was demoted or expelled (T57a)
        if (event.isHostedByCommunity()) {
            return staff;
        }
        return staff || event.getOrganizer().getId().equals(user.getId());
    }

    private boolean isCommunityStaff(Long communityId, Long userId) {
        Optional<CommunityMember> member = communityMemberRepository.findByCommunityIdAndUserAccountId(communityId, userId);
        return member.filter(m -> m.getStatus() != MemberStatus.BANNED)
                .map(m -> m.getRole() == CommunityRole.OWNER || m.getRole() == CommunityRole.MODERATOR)
                .orElse(false);
    }

    private static void validateEnd(Instant startsAt, Instant endsAt) {
        if (endsAt != null && !endsAt.isAfter(startsAt)) {
            throw new BadRequestException("El evento tiene que terminar después de empezar");
        }
    }

    private static void validateSpan(Instant startsAt, Instant endsAt) {
        if (endsAt != null && endsAt.isAfter(startsAt.plus(MAX_SPAN))) {
            // BUG-191: or it would stay «En curso» for good and never be celebrated nor ask «¿Fuiste?»
            throw new BadRequestException("Una quedada puede durar como mucho una semana");
        }
    }

    /** BUG-190: a start too far ahead is a 400, not an overflow or a date PostgreSQL rejects (500). */
    public static void requireNotTooFar(Instant startsAt, Instant now) {
        if (startsAt.isAfter(now.plus(MAX_AHEAD))) {
            throw new BadRequestException("La quedada no puede empezar dentro de más de tres años");
        }
    }

    /** What a published event needs (T57b, Q-4), in the order of the form: code and what the button says is missing. */
    private static Map<String, String> missingToPublish(Event event) {
        Map<String, String> missing = new LinkedHashMap<>();
        if (event.getLatitude() == null || event.getLongitude() == null) {
            missing.put("meetingPoint", "punto en el mapa");
        }
        if (isUndefinedPlace(event.getMeetingPointName())) {
            missing.put("meetingPointName", "nombre del punto de encuentro");
        }
        if (event.getDistanceKm() == null) {
            missing.put("distanceKm", "distancia");
        }
        if (event.getLevel() == null) {
            missing.put("level", "nivel");
        }
        if (event.getTerrain() == null) {
            missing.put("terrain", "terreno");
        }
        return missing;
    }

    // «Por definir» is not a place (brief §5): blank, or that text with any case and accents
    private static boolean isUndefinedPlace(String name) {
        if (name == null || name.isBlank()) {
            return true;
        }
        String plain = java.text.Normalizer.normalize(name.strip().toLowerCase(java.util.Locale.ROOT), java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "");
        return plain.equals("por definir");
    }

    private static void requireComplete(Event event) {
        Map<String, String> missing = missingToPublish(event);
        if (!missing.isEmpty()) {
            throw new IncompleteEventException(missing);
        }
    }

    /** Edit of a published event: 422 when the change leaves without value something it needs and that this change touched. */
    static void requireNotCleared(Event event, UpdateEventDto changes) {
        Map<String, String> missing = missingToPublish(event);
        Map<String, Boolean> touched = Map.of(
                "meetingPoint", changes.has("latitude") || changes.has("longitude"),
                "meetingPointName", changes.has("meetingPointName"),
                "distanceKm", changes.has("distanceKm"),
                "level", changes.has("level"),
                "terrain", changes.has("terrain"));
        missing.keySet().removeIf(code -> !touched.get(code));
        if (!missing.isEmpty()) {
            throw new IncompleteEventException(missing);
        }
    }

    /** The end from the duration; without one, the endsAt sent (old clients) or none. */
    private static Instant endFrom(Instant startsAt, Integer durationMin, Instant endsAt) {
        return durationMin != null ? startsAt.plus(Duration.ofMinutes(durationMin)) : endsAt;
    }

    /** The duration sent or, from an end alone, its whole minutes (up to a week, as the column allows). */
    private static Integer durationFrom(Instant startsAt, Integer durationMin, Instant endsAt) {
        if (durationMin != null || endsAt == null || !endsAt.isAfter(startsAt)) {
            return durationMin;
        }
        long minutes = (Duration.between(startsAt, endsAt).getSeconds() + 59) / 60;
        return minutes <= MAX_DURATION_MIN ? (int) minutes : null;
    }

    /**
     * Route and registration links (T57a): besides the https of the DTO, a real host, no user info (https://strava.com@evil.example)
     * and no control or bidi characters that could disguise where it goes.
     */
    static void validateLink(String url) {
        if (url == null) {
            return;
        }
        boolean safe;
        try {
            java.net.URI uri = new java.net.URI(url);
            safe = "https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null && uri.getRawUserInfo() == null
                    && url.codePoints().noneMatch(c -> Character.getType(c) == Character.CONTROL || Character.getType(c) == Character.FORMAT);
        } catch (java.net.URISyntaxException e) {
            safe = false;
        }
        if (!safe) {
            throw new BadRequestException("El enlace no es válido");
        }
    }

    static void validatePace(Integer min, Integer max) {
        if (min != null && max != null && min > max) {
            throw new BadRequestException("El ritmo más rápido no puede ser mayor que el más lento");
        }
    }

    private boolean isActiveMember(Long communityId, Long userId) {
        return communityMemberRepository.findByCommunityIdAndUserAccountId(communityId, userId)
                .filter(m -> m.getStatus() == MemberStatus.ACTIVE)
                .isPresent();
    }

    static void validateCoordinates(Double latitude, Double longitude) {
        if ((latitude == null) != (longitude == null)) {
            throw new BadRequestException("Indica latitud y longitud, o ninguna de las dos");
        }
    }

    static EventStatus statusAt(Event event, Instant now) {
        if (event.getStatus() == EventStatus.CANCELLED || event.getStatus() == EventStatus.DRAFT) {
            return event.getStatus();
        }
        return EventSchedule.isOver(event.getStartsAt(), event.getEndsAt(), now) ? EventStatus.FINISHED : EventStatus.SCHEDULED;
    }

    private EventDetailsDto toDetails(Event event, UserAccount user, AttendeeStatus myStatus) {
        Instant now = Instant.now();
        boolean editable = canEdit(event, user);
        Community community = event.getCommunity();
        UserAccount organizer = event.getOrganizer();
        UserProfile profile = organizer.getProfile();
        // T87a: the host, unless her account is hidden or a block stands between her and whoever looks
        UserAccount host = event.getHost();
        if (host != null && (host.isDeactivated()
                || (!host.getId().equals(user.getId()) && blockService.isBlockedEitherWay(user.getId(), host.getId())))) {
            host = null;
        }
        UserProfile hostProfile = host != null ? host.getProfile() : null;
        return new EventDetailsDto(
            event.getPublicId(),
            event.getTitle(),
            event.getDescription(),
            event.getType(),
            statusAt(event, now),
            event.getStartsAt(),
            event.getEndsAt(),
            event.getTimezone(),
            event.getMeetingPointName(),
            event.getLatitude(),
            event.getLongitude(),
            event.getCity(),
            event.getDistanceKm(),
            event.getElevationGainM(),
            event.getCapacity(),
            event.getAttendeeCount(),
            event.getVisibility(),
            // A deleted community (BUG-152) is not shown: no name, no seal, no link that goes nowhere
            community != null && community.getDeletedAt() == null ? community.getPublicId() : null,
            community != null && community.getDeletedAt() == null ? community.getSlug() : null,
            community != null && community.getDeletedAt() == null ? community.getName() : null,
            community != null && community.getDeletedAt() == null && community.getVerifiedAt() != null,
            organizer.getUsername(),
            profile != null ? profile.getFullName() : null,
            profile != null ? profile.getProfilePictureUrl() : null,
            organizer.getVerifiedAt() != null,
            event.getImageUrl(),
            event.getCancelReason(),
            event.getCancelledAt(),
            myStatus,
            editable,
            attendeeRepository.countWaitlist(event.getId()),
            attendeeRepository.findWaitlistPosition(event.getId(), user.getId()).orElse(null),
            event.getStatus() != EventStatus.CANCELLED && EventSchedule.isInProgress(event.getStartsAt(), event.getEndsAt(), now),
            event.getLevel(),
            event.getTerrain(),
            event.getPaceMinSPerKm(),
            event.getPaceMaxSPerKm(),
            event.isNoOneLeftBehind(),
            event.getDurationMin(),
            event.getRouteUrl(),
            event.getExternalUrl(),
            event.isHostedByCommunity(),
            attendeeRepository.countMaybe(event.getId()),
            event.getCelebratedAt(),
            isAttendanceOpen(event, now),
            event.getCelebratedAt() != null && canSeeAttendedCount(event, user) ? attendeeRepository.countAttended(event.getId()) : null,
            attendeeRepository.findAttended(event.getId(), user.getId()).orElse(null),
            canManageAttendance(event, user),
            editable && event.isVisibilityCustom(),
            editable ? visibilityChoices(event, user) : List.of(),
            host != null ? host.getUsername() : null,
            hostProfile != null ? hostProfile.getFullName() : null,
            hostProfile != null ? hostProfile.getProfilePictureUrl() : null,
            event.getMeetingPointPhotoUrl(),
            event.getWhatToBring(),
            event.isHasStop(),
            event.isHasStop() ? event.getStopNote() : null,
            event.getRegroupPoint(),
            seriesOf(event, user),
            tagsOf(event)
        );
    }

    /** T84: the active ones, in the order of the chips (a deactivated tag is no longer shown). */
    static List<TagDto> tagsOf(Event event) {
        return event.getTags().stream()
                .filter(Tag::isActive)
                .sorted(java.util.Comparator.comparingInt(Tag::getPosition)
                        .thenComparing(Tag::getName))
                .map(t -> new TagDto(t.getSlug(), t.getName()))
                .toList();
    }

    private EventSeriesDto seriesOf(Event event, UserAccount user) {
        EventSeries series = event.getSeries();
        if (series == null) {
            return null;
        }
        // T80c: empty when she is not in it; true while «¿Sigues en la serie?» waits for her answer
        Optional<Boolean> stillInAsked = seriesRepository.findStillInAsked(series.getId(), user.getId());
        return new EventSeriesDto(series.getPublicId(), series.getFrequency(), series.getFirstDate().getDayOfWeek(),
                series.getLocalTime(), series.getTimezone(), series.getEndsOn(), series.isActive(),
                stillInAsked.isPresent(), event.isSeriesDetached(), stillInAsked.orElse(false));
    }
}
