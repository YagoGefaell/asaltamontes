package io.github.yagogefaell.asaltamontes.event.service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.yagogefaell.asaltamontes.common.exceptions.BadRequestException;
import io.github.yagogefaell.asaltamontes.common.exceptions.ConflictException;
import io.github.yagogefaell.asaltamontes.common.exceptions.ForbiddenException;
import io.github.yagogefaell.asaltamontes.common.exceptions.NotFoundException;
import io.github.yagogefaell.asaltamontes.community.domain.Community;
import io.github.yagogefaell.asaltamontes.event.domain.Event;
import io.github.yagogefaell.asaltamontes.event.domain.EventAttendee;
import io.github.yagogefaell.asaltamontes.event.domain.EventSeries;
import io.github.yagogefaell.asaltamontes.event.domain.EventStatus;
import io.github.yagogefaell.asaltamontes.event.domain.EventVisibility;
import io.github.yagogefaell.asaltamontes.event.domain.SeriesTemplate;
import io.github.yagogefaell.asaltamontes.event.dto.CreateEventDto;
import io.github.yagogefaell.asaltamontes.event.dto.EventDetailsDto;
import io.github.yagogefaell.asaltamontes.event.dto.RepeatDto;
import io.github.yagogefaell.asaltamontes.event.dto.UpdateEventDto;
import io.github.yagogefaell.asaltamontes.event.repository.EventRepository;
import io.github.yagogefaell.asaltamontes.event.repository.EventSeriesRepository;
import io.github.yagogefaell.asaltamontes.infrastructure.ratelimit.UserActionLimiter;
import io.github.yagogefaell.asaltamontes.media.domain.MediaPurpose;
import io.github.yagogefaell.asaltamontes.media.service.MediaReferenceService;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import io.github.yagogefaell.asaltamontes.user.service.BlockService;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;

/**
 * Recurring events (T80a, D-065). A series keeps its next {@value #AHEAD} occurrences as normal events: made when it is
 * created and kept by {@link io.github.yagogefaell.asaltamontes.event.maintenance.EventSeriesJob}. Joining the series
 * puts her in every occurrence still to start and in the ones to come; leaving one occurrence does not take her out of
 * the series. Editing or cancelling one occurrence only touches it ({@link EventService}); editing the series changes
 * the ones still to start that were not edited by hand, cancelling it cancels them all. Each of these tells people once.
 *
 * <p>Locks, always in this order: block pair and community membership (as {@link EventService#join}), the series row,
 * then event rows. The job only takes the series and its new events, so a block or an expulsion that waits for the
 * series then finds the new occurrence (see {@link EventService#lockSeries}).
 */
@Service
@RequiredArgsConstructor
public class EventSeriesService {

    /** How many occurrences still to start a series keeps. */
    public static final int AHEAD = 4;

    private final EventService eventService;
    private final EventRepository eventRepository;
    private final EventSeriesRepository seriesRepository;
    private final EntityManager entityManager;
    private final BlockService blockService;
    private final UserActionLimiter limiter;
    private final ApplicationEventPublisher eventPublisher;
    private final MediaReferenceService mediaReferences;
    private final TagService tagService;

    /**
     * A new event that repeats: the first occurrence is created as any event (same checks, limit of open events, notice to
     * the community), then the series from it and the next ones. A series counts as one towards the limit (D-062).
     */
    @Transactional
    public EventDetailsDto create(CreateEventDto request, UserAccount organizer) {
        RepeatDto repeat = request.repeat();
        if (Boolean.FALSE.equals(request.publish())) {
            throw new BadRequestException("Una quedada que se repite se publica al crearla");
        }
        String timezone = EventTimezones.require(request.timezone());
        EventService.requireNotTooFar(request.startsAt(), Instant.now()); // before atZone, which overflows (BUG-190)
        ZonedDateTime start = request.startsAt().atZone(ZoneId.of(timezone));
        if (repeat.endsOn() != null && repeat.endsOn().isBefore(start.toLocalDate())) {
            throw new BadRequestException("La serie no puede terminar antes de la primera quedada");
        }

        EventDetailsDto created = eventService.create(request, organizer);
        Event first = eventRepository.findByPublicId(created.id()).orElseThrow();
        EventSeries series = new EventSeries();
        series.setOrganizer(first.getOrganizer());
        series.setCommunity(first.getCommunity());
        series.setHostedByCommunity(first.isHostedByCommunity());
        series.setFrequency(repeat.frequency());
        series.setFirstDate(start.toLocalDate());
        series.setLocalTime(start.toLocalTime().truncatedTo(ChronoUnit.MINUTES));
        series.setTimezone(timezone);
        series.setEndsOn(repeat.endsOn());
        series.setTemplate(SeriesTemplate.of(first));
        series = seriesRepository.saveAndFlush(series);
        first.setSeries(series);
        first.setSeriesIndex(0);
        eventRepository.saveAndFlush(first);

        generate(series, Instant.now());
        return eventService.details(first, organizer);
    }

    /**
     * The daily job, for one series: keeps {@value #AHEAD} occurrences still to start, under the series lock (idempotent:
     * each index exists once). Only while its organizer could still create them by hand: her account gone or her
     * community deleted ends it (and cancels what is left); out of the community, her own series end the same way and one
     * signed by the community just stops (its occurrences stay, as its events do); suspended or in the grace period of a
     * deletion she can still undo, it waits. Returns how many occurrences it made.
     */
    @Transactional
    public int maintain(Long seriesId, Instant now) {
        seriesRepository.lockCommunityForShare(seriesId);
        seriesRepository.lockById(seriesId);
        EventSeries series = seriesRepository.findById(seriesId).orElse(null);
        if (series == null) {
            return 0;
        }
        entityManager.refresh(series);
        return mayGenerate(series, now) ? generate(series, now) : 0;
    }

    /**
     * Whether its organizer could still create its occurrences by hand (see {@link #maintain}), ending or stopping it when
     * she never will again. Every path that makes occurrences asks first. The caller holds the series lock.
     */
    private boolean mayGenerate(EventSeries series, Instant now) {
        if (!series.isActive()) {
            return false;
        }
        Long seriesId = series.getId();
        UserAccount organizer = series.getOrganizer();
        Community community = series.getCommunity();
        if (organizer.getDeletedAt() != null) {
            eventService.endSeries(seriesId, "La organizadora ha eliminado su cuenta", organizer.getId(), now);
            return false;
        }
        if (community != null && (community.getDeletedAt() != null || community.getMergedIntoId() != null)) {
            eventService.endSeries(seriesId, "La comunidad se ha borrado", organizer.getId(), now);
            return false;
        }
        if (!eventService.mayCreateIn(community, organizer.getId(), series.isHostedByCommunity())) {
            if (series.isHostedByCommunity()) {
                series.setCancelledAt(now);
                seriesRepository.saveAndFlush(series);
            } else {
                eventService.endSeries(seriesId, "La organizadora ya no está en la comunidad", organizer.getId(), now);
            }
            return false;
        }
        // Both can end by themselves (or be undone): the series waits and goes on then
        return !organizer.isDeactivated() && !organizer.isSuspended();
    }

    /** Creates the occurrences missing to have {@value #AHEAD} after {@code now}, and puts the members in them. */
    private int generate(EventSeries series, Instant now) {
        int ahead = seriesRepository.findOccurrenceIdsAfter(series.getId(), now).size();
        int index = seriesRepository.findMaxIndex(series.getId()).orElse(-1) + 1;
        int created = 0;
        List<Long> members = null;
        while (ahead < AHEAD && series.includes(index)) {
            // A job that did not run for a while skips the dates already gone
            if (series.startOf(index).isAfter(now)) {
                Event occurrence = eventService.createOccurrence(series, index);
                if (members == null) {
                    members = seriesRepository.findMemberIds(series.getId());
                }
                for (Long memberId : members) {
                    eventService.enrolSeriesMember(occurrence, memberId);
                }
                // T80b: the host of the series, once she is in it
                if (series.getTemplate().hostId() != null) {
                    eventService.applySeriesHost(occurrence, series.getTemplate().hostId());
                }
                ahead++;
                created++;
            }
            index++;
        }
        return created;
    }

    /**
     * «Apuntarme a todas»: she joins the series of this occurrence and every occurrence of it still to start that she can
     * see (going, or on the waitlist when full), and the ones to come. Same checks as joining one (404 if she cannot see
     * it, 403 expelled); the organizer is told once. Idempotent.
     */
    @Transactional
    public EventDetailsDto join(UUID eventPublicId, UserAccount user) {
        Event event = eventService.findJoinable(eventPublicId, user);
        EventSeries series = requireSeries(event);
        Long organizerId = series.getOrganizer().getId();
        if (organizerId.equals(user.getId())) {
            throw new ConflictException("La organizadora ya va a todas las quedadas de la serie");
        }
        blockService.lockPair(user.getId(), organizerId);
        eventService.lockMembership(event, user);
        lockSeries(series);
        // Again with the locks held: an expulsion or a block that committed meanwhile wins
        eventService.requireNotBanned(event, user);
        if (eventService.isBlockedFromEvent(event, user)) {
            throw new NotFoundException("Evento no encontrado");
        }
        if (!series.isActive()) {
            throw new ConflictException("La serie ya no continúa");
        }
        seriesRepository.addMember(series.getId(), user.getId());

        boolean first = true;
        for (Long occurrenceId : seriesRepository.findUpcomingOccurrenceIds(series.getId(), Instant.now())) {
            Event occurrence = eventService.lockOccurrence(occurrenceId);
            // One edited by hand may be seen by fewer people
            if (occurrence == null || occurrence.getStatus() != EventStatus.SCHEDULED
                    || !occurrence.getStartsAt().isAfter(Instant.now())
                    || !eventRepository.canView(occurrenceId, user.getId())) {
                continue;
            }
            EventAttendee attendee = eventService.enrol(occurrence, user.getId());
            if (attendee != null) {
                eventService.joined(occurrence, user.getId(), attendee.getStatus(), first, null);
                first = false;
            }
        }
        return eventService.details(event, user);
    }

    /**
     * She leaves the series and every occurrence of it still to start (the one under way, if any, stays). Idempotent.
     * Like leaving an event, possible after a block: then null (the controller answers 204).
     */
    @Transactional
    public EventDetailsDto leave(UUID eventPublicId, UserAccount user) {
        Event event = eventService.findViewable(eventPublicId, user);
        EventSeries series = requireSeries(event);
        if (series.getOrganizer().getId().equals(user.getId())) {
            throw new ConflictException("La organizadora no puede salir de su serie; si no se va a hacer, cancélala");
        }
        lockSeries(series);
        leaveSeries(series, user.getId(), Instant.now());
        if (eventService.isBlockedFromEvent(event, user)) {
            return null;
        }
        return eventService.details(event, user);
    }

    /**
     * T80c (D-065.4b): «Sí» to «¿Sigues en la serie?». She stays, and only the occurrences after now count towards the next
     * question. Idempotent; 409 when she is no longer in the series (she was taken out for not answering, or left).
     */
    @Transactional
    public EventDetailsDto stay(UUID eventPublicId, UserAccount user) {
        Event event = eventService.findVisible(eventPublicId, user);
        EventSeries series = requireSeries(event);
        lockSeries(series);
        if (seriesRepository.answerStillIn(series.getId(), user.getId(), Instant.now()) == 0
                && !seriesRepository.isMember(series.getId(), user.getId())) {
            throw new ConflictException("Ya no estás en esta serie");
        }
        return eventService.details(event, user);
    }

    /**
     * T80c: asks a member «¿Sigues en la serie?» (the daily job found her occurrences without confirming). The question
     * points at the next occurrence; without one there is no place to free, so nobody is asked. Once per question: the
     * claim only takes a member who has none pending. Returns whether she was asked.
     */
    @Transactional
    public boolean askStillIn(Long seriesId, Long userId, Instant now) {
        seriesRepository.lockById(seriesId);
        EventSeries series = seriesRepository.findById(seriesId).orElse(null);
        if (series == null) {
            return false;
        }
        entityManager.refresh(series);
        List<Long> upcoming = seriesRepository.findUpcomingOccurrenceIds(seriesId, now);
        if (!series.isActive() || upcoming.isEmpty() || seriesRepository.claimStillIn(seriesId, userId, now) == 0) {
            return false;
        }
        eventPublisher.publishEvent(new SeriesStillInAsked(upcoming.get(0), userId));
        return true;
    }

    /**
     * T80c: she did not answer «¿Sigues en la serie?» in time, so she leaves it and the occurrences still to start, without
     * any penalty (as if she had left herself, without notices to her). Checked again under the series lock: an answer or a
     * leave that committed meanwhile wins. Returns whether she was taken out.
     */
    @Transactional
    public boolean dropUnanswered(Long seriesId, Long userId, Instant askedBefore, Instant now) {
        seriesRepository.lockById(seriesId);
        EventSeries series = seriesRepository.findById(seriesId).orElse(null);
        if (series == null || !seriesRepository.isStillInUnansweredSince(seriesId, userId, askedBefore)) {
            return false;
        }
        entityManager.refresh(series);
        leaveSeries(series, userId, now);
        return true;
    }

    /** Out of the series and of its occurrences still to start (the one under way stays). The caller holds the series lock. */
    private void leaveSeries(EventSeries series, Long userId, Instant now) {
        seriesRepository.removeMember(series.getId(), userId);
        if (userId.equals(series.getTemplate().hostId())) {
            // T80b: no longer the host of the ones to come; coming back does not make her host again by itself
            series.setTemplate(series.getTemplate().withHostId(null));
            seriesRepository.saveAndFlush(series);
        }
        for (Long occurrenceId : seriesRepository.findUpcomingOccurrenceIds(series.getId(), now)) {
            Event occurrence = eventService.lockOccurrence(occurrenceId);
            if (occurrence != null) {
                eventService.leaveOccurrence(occurrence, userId);
            }
        }
    }

    /**
     * Edits the series from one of its occurrences (PATCH, D-020): the template of the ones to come and every occurrence
     * still to start that was not edited by hand. Its date cannot change here, only its local {@code time} (each keeps its
     * day) and its last day ({@code endsOn}; the ones after it are cancelled). Who can edit it: who can edit its events.
     * The people in them are told once.
     */
    @Transactional
    public EventDetailsDto update(UUID eventPublicId, SeriesChanges request, UserAccount user) {
        limiter.eventEdit(user.getId());
        UpdateEventDto changes = request.fields();
        for (String dated : List.of("startsAt", "endsAt", "timezone")) {
            if (changes.has(dated)) {
                throw new BadRequestException("La fecha de la serie no se cambia así: cambia la hora (time) o edita una quedada");
            }
        }
        EventService.requireRequiredFields(changes);
        if (changes.has("noOneLeftBehind") && changes.noOneLeftBehind() == null) {
            throw new BadRequestException("El campo noOneLeftBehind no puede quedar vacío");
        }
        if (changes.has("hasStop") && changes.hasStop() == null) {
            throw new BadRequestException("El campo hasStop no puede quedar vacío");
        }
        Event event = eventService.findVisible(eventPublicId, user);
        EventSeries series = requireSeries(event);
        if (!eventService.canEdit(event, user)) {
            throw new ForbiddenException("Solo la organizadora o la moderación de la comunidad pueden editar la serie");
        }
        seriesRepository.lockCommunityForShare(series.getId());
        lockSeries(series);
        if (!series.isActive()) {
            throw new ConflictException("No se puede editar una serie cancelada");
        }
        if (changes.has("visibility") && changes.visibility() != null) {
            eventService.requireVisibilityChoice(series.getCommunity(), user, changes.visibility());
        }
        if (changes.has("tags")) {
            // T84: checked once for the template, as for each occurrence (only the active list, at most 3)
            tagService.resolve(changes.tags());
        }
        if (request.hasEndsOn() && request.endsOn() != null && request.endsOn().isBefore(series.getFirstDate())) {
            throw new BadRequestException("La serie no puede terminar antes de la primera quedada");
        }

        // T80b: the host of the series (a member of it or its organizer) and the photo of the meeting point, checked once
        Long hostId = request.hasHost() ? eventService.seriesHostId(series, request.host(), user) : series.getTemplate().hostId();
        MediaReferenceService.Linked photo = null;
        if (changes.has("meetingPointPhotoMediaId")
                && !Objects.equals(changes.meetingPointPhotoMediaId(), series.getTemplate().meetingPointPhotoMediaId())) {
            photo = mediaReferences.link(changes.meetingPointPhotoMediaId(), null, MediaPurpose.EVENT_IMAGE, user.getId(), null);
        }

        // The template first, checked as a published event would be (the ones to come are made from it)
        SeriesTemplate template = applied(series.getTemplate(), changes,
                EventService.defaultVisibility(series.getCommunity(), series.getOrganizer()), photo, hostId);
        Event scratch = new Event();
        template.applyTo(scratch);
        EventService.validatePace(template.paceMinSPerKm(), template.paceMaxSPerKm());
        EventService.validateCoordinates(template.latitude(), template.longitude());
        if (changes.has("routeUrl")) EventService.validateLink(template.routeUrl());
        if (changes.has("externalUrl")) EventService.validateLink(template.externalUrl());
        EventService.requireNotCleared(scratch, changes);
        series.setTemplate(template);
        boolean timeChanges = request.time() != null && !request.time().equals(series.getLocalTime());
        if (timeChanges) {
            series.setLocalTime(request.time().truncatedTo(ChronoUnit.MINUTES));
        }
        if (request.hasEndsOn()) {
            series.setEndsOn(request.endsOn());
        }
        seriesRepository.saveAndFlush(series);

        Instant now = Instant.now();
        List<Long> beyondEnd = new ArrayList<>();
        List<Long> updated = new ArrayList<>();
        Set<String> changedFields = new LinkedHashSet<>();
        for (Long occurrenceId : seriesRepository.findUpcomingOccurrenceIds(series.getId(), now)) {
            Event occurrence = eventService.lockOccurrence(occurrenceId);
            if (occurrence == null) {
                continue;
            }
            if (!series.includes(occurrence.getSeriesIndex())) {
                beyondEnd.add(occurrenceId);
                continue;
            }
            if (occurrence.isSeriesDetached()) {
                continue;
            }
            if (request.hasHost()) {
                // Like choosing the host of one event: nobody is told
                eventService.applySeriesHost(occurrence, hostId);
            }
            UpdateEventDto own = changes;
            if (timeChanges) {
                Instant start = series.startOf(occurrence.getSeriesIndex());
                // Moved to a time already gone today: that one keeps its time
                own = start.isAfter(now) ? changes.withStartsAt(start) : changes;
            }
            if (own.present() == null || own.present().isEmpty()) {
                continue;
            }
            List<String> changed = eventService.applyChanges(occurrence, own, user);
            if (!changed.isEmpty()) {
                updated.add(occurrenceId);
                changedFields.addAll(changed);
            }
        }
        if (!updated.isEmpty()) {
            eventPublisher.publishEvent(new EventSeriesUpdated(updated, user.getId(), List.copyOf(changedFields)));
        }
        if (!beyondEnd.isEmpty()) {
            List<Long> cancelled = eventService.cancelOccurrences(beyondEnd, "La serie termina antes", user.getId());
            if (!cancelled.isEmpty()) {
                eventPublisher.publishEvent(new EventSeriesCancelled(cancelled, "La serie termina antes", user.getId()));
            }
        }
        // A later end, or none any more: the ones missing are made now, if they could be by hand
        if (mayGenerate(series, now)) {
            generate(series, now);
        }
        return eventService.details(event, user);
    }

    /**
     * Cancels the series from one of its occurrences: no more occurrences, and the ones still to start are cancelled (the
     * people in them are told once). Who can cancel it: who can cancel its events. Idempotent.
     */
    @Transactional
    public EventDetailsDto cancel(UUID eventPublicId, String reason, UserAccount user) {
        Event event = eventService.findVisible(eventPublicId, user);
        EventSeries series = requireSeries(event);
        if (!eventService.canEdit(event, user)) {
            throw new ForbiddenException("Solo la organizadora o la moderación de la comunidad pueden cancelar la serie");
        }
        eventService.endSeries(series.getId(), reason, user.getId(), Instant.now());
        return eventService.details(event, user);
    }

    /**
     * The changes of a series: the fields of its events, plus its local time, its last day and (T80b) its host: a
     * username, or null for none.
     */
    public record SeriesChanges(UpdateEventDto fields, LocalTime time, boolean hasEndsOn, LocalDate endsOn, boolean hasHost,
            String host) {

        public SeriesChanges(UpdateEventDto fields, LocalTime time, boolean hasEndsOn, LocalDate endsOn) {
            this(fields, time, hasEndsOn, endsOn, false, null);
        }
    }

    private void lockSeries(EventSeries series) {
        seriesRepository.lockById(series.getId());
        entityManager.refresh(series);
    }

    private static EventSeries requireSeries(Event event) {
        if (event.getSeries() == null) {
            throw new NotFoundException("Esta quedada no se repite");
        }
        return event.getSeries();
    }

    /**
     * The template with a PATCH applied (D-020); a null visibility follows the setting again (T95). {@code photo}: the
     * photo just linked, or null when it does not change; {@code hostId}: the host it will have.
     */
    static SeriesTemplate applied(SeriesTemplate t, UpdateEventDto c, EventVisibility setting, MediaReferenceService.Linked photo,
            Long hostId) {
        boolean hasStop = c.has("hasStop") ? c.hasStop() : t.hasStop();
        EventVisibility visibility = t.visibility();
        boolean custom = t.visibilityCustom();
        if (c.has("visibility")) {
            visibility = c.visibility() == null ? setting : c.visibility();
            custom = visibility != setting;
        }
        return new SeriesTemplate(
                c.has("title") ? c.title().strip() : t.title(),
                c.has("description") ? c.description() : t.description(),
                c.has("type") ? c.type() : t.type(),
                c.has("durationMin") ? c.durationMin() : t.durationMin(),
                c.has("meetingPointName") ? c.meetingPointName() : t.meetingPointName(),
                c.has("latitude") ? c.latitude() : t.latitude(),
                c.has("longitude") ? c.longitude() : t.longitude(),
                c.has("city") ? c.city() : t.city(),
                c.has("distanceKm") ? c.distanceKm() : t.distanceKm(),
                c.has("elevationGainM") ? c.elevationGainM() : t.elevationGainM(),
                c.has("capacity") ? c.capacity() : t.capacity(),
                c.has("level") ? c.level() : t.level(),
                c.has("terrain") ? c.terrain() : t.terrain(),
                c.has("paceMinSPerKm") ? c.paceMinSPerKm() : t.paceMinSPerKm(),
                c.has("paceMaxSPerKm") ? c.paceMaxSPerKm() : t.paceMaxSPerKm(),
                c.has("noOneLeftBehind") ? c.noOneLeftBehind() : t.noOneLeftBehind(),
                c.has("routeUrl") ? c.routeUrl() : t.routeUrl(),
                c.has("externalUrl") ? c.externalUrl() : t.externalUrl(),
                visibility,
                custom,
                photo != null ? photo.mediaId() : t.meetingPointPhotoMediaId(),
                photo != null ? photo.url() : t.meetingPointPhotoUrl(),
                c.has("whatToBring") ? EventService.blankToNull(c.whatToBring()) : t.whatToBring(),
                hasStop,
                !hasStop ? null : c.has("stopNote") ? EventService.blankToNull(c.stopNote()) : t.stopNote(),
                c.has("regroupPoint") ? EventService.blankToNull(c.regroupPoint()) : t.regroupPoint(),
                hostId,
                c.has("tags") ? List.copyOf(TagService.normalized(c.tags())) : t.tags());
    }
}
