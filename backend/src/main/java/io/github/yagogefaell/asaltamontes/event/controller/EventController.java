package io.github.yagogefaell.asaltamontes.event.controller;

import java.math.BigDecimal;
import java.net.URI;
import java.time.Instant;
import java.util.UUID;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import io.github.yagogefaell.asaltamontes.analytics.domain.EventOrigin;
import io.github.yagogefaell.asaltamontes.analytics.domain.ShareChannel;
import io.github.yagogefaell.asaltamontes.event.domain.AttendeeStatus;
import io.github.yagogefaell.asaltamontes.event.domain.EventLevel;
import io.github.yagogefaell.asaltamontes.event.domain.EventTerrain;
import io.github.yagogefaell.asaltamontes.event.domain.EventType;
import io.github.yagogefaell.asaltamontes.event.dto.AttendanceDto;
import io.github.yagogefaell.asaltamontes.event.dto.CancelEventDto;
import io.github.yagogefaell.asaltamontes.event.dto.EventFilter;
import io.github.yagogefaell.asaltamontes.event.dto.EventAttendeeDto;
import io.github.yagogefaell.asaltamontes.event.dto.CreateEventDto;
import io.github.yagogefaell.asaltamontes.event.dto.EventDetailsDto;
import io.github.yagogefaell.asaltamontes.event.dto.EventSummaryDto;
import io.github.yagogefaell.asaltamontes.event.dto.UpcomingNearDto;
import io.github.yagogefaell.asaltamontes.event.service.EventService;
import io.github.yagogefaell.asaltamontes.event.service.SimilarEventsService;
import io.github.yagogefaell.asaltamontes.event.service.UpcomingNearService;
import io.github.yagogefaell.asaltamontes.event.service.UpdateEventReader;
import io.github.yagogefaell.asaltamontes.message.dto.EventChatDto;
import io.github.yagogefaell.asaltamontes.message.service.EventChatService;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/events")
@RequiredArgsConstructor
public class EventController {

    private final EventService eventService;
    private final UpdateEventReader updateEventReader;
    private final EventChatService eventChatService;
    private final UpcomingNearService upcomingNearService;
    private final SimilarEventsService similarEventsService;
    private final io.github.yagogefaell.asaltamontes.event.service.EventSeriesService eventSeriesService;
    private final io.github.yagogefaell.asaltamontes.event.service.EventNoticeService eventNoticeService;

    @PostMapping
    public ResponseEntity<EventDetailsDto> createEvent(
            @AuthenticationPrincipal UserAccount currentUser,
            @Valid @RequestBody CreateEventDto request) {
        // T80a: with repeat, a series and its first occurrences (the answer is the first one)
        EventDetailsDto created = request.repeat() != null
                ? eventSeriesService.create(request, currentUser)
                : eventService.create(request, currentUser);
        return ResponseEntity.created(URI.create("/api/events/" + created.id())).body(created);
    }

    /** Events the user can see, soonest first; by default the upcoming ones. All filters are optional. */
    @GetMapping
    public ResponseEntity<Page<EventSummaryDto>> searchEvents(
            @AuthenticationPrincipal UserAccount currentUser,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            @RequestParam(required = false) EventType type,
            @RequestParam(required = false) UUID communityId,
            @RequestParam(required = false) String city,
            @RequestParam(required = false) BigDecimal minDistance,
            @RequestParam(required = false) BigDecimal maxDistance,
            @RequestParam(required = false) Double minLat,
            @RequestParam(required = false) Double maxLat,
            @RequestParam(required = false) Double minLng,
            @RequestParam(required = false) Double maxLng,
            @RequestParam(required = false) String organizer,
            @RequestParam(required = false) String attending,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String followedBy,
            // T84: what kind of event (see EventFilter.Traits)
            @RequestParam(required = false) EventLevel level,
            @RequestParam(required = false) EventTerrain terrain,
            @RequestParam(required = false) Integer pace,
            @RequestParam(required = false) String tag,
            @RequestParam(required = false) EventFilter.TimeOfDay timeOfDay,
            @PageableDefault(size = 20) Pageable pageable) {
        EventFilter filter = EventFilter.of(from, to, type, communityId, city, minDistance, maxDistance,
                minLat, maxLat, minLng, maxLng, organizer, attending, q, followedBy)
                .withTraits(EventFilter.Traits.of(level, terrain, pace, tag, timeOfDay));
        return ResponseEntity.ok(eventService.search(currentUser, filter, pageable));
    }

    /**
     * «Próximas cerca de ti» (T59a, V-1): published events of her communities and public ones around her zone, soonest
     * first; 7 days and 25 km, or 14 days and 50 km when there are fewer than 3. Without a zone, only her communities.
     */
    @GetMapping("/upcoming-near")
    public ResponseEntity<UpcomingNearDto> getUpcomingNear(
            @AuthenticationPrincipal UserAccount currentUser,
            @RequestParam(required = false) Integer limit) {
        return ResponseEntity.ok(upcomingNearService.upcomingNear(currentUser, limit));
    }

    /**
     * T78 (D-062): published events she can see within 1 km and 1 h (in the configuration) of the one she is creating, the
     * closest in time first, at most 3. A notice in the form, never a block.
     */
    @GetMapping("/similar")
    public ResponseEntity<java.util.List<EventSummaryDto>> getSimilarEvents(
            @AuthenticationPrincipal UserAccount currentUser,
            @RequestParam Instant startsAt,
            @RequestParam double lat,
            @RequestParam double lng) {
        return ResponseEntity.ok(similarEventsService.similar(currentUser, startsAt, lat, lng));
    }

    /** T79c: the celebrated events that still wait for her «¿Fuiste?» (at most 3, the most recent first). */
    @GetMapping("/attendance/pending")
    public ResponseEntity<java.util.List<io.github.yagogefaell.asaltamontes.event.dto.PendingAttendanceDto>> getPendingAttendance(
            @AuthenticationPrincipal UserAccount currentUser) {
        return ResponseEntity.ok(eventService.pendingAttendance(currentUser));
    }

    /** Her drafts (T57b): only the ones she organizes, soonest first. */
    @GetMapping("/drafts")
    public ResponseEntity<Page<EventSummaryDto>> getMyDrafts(
            @AuthenticationPrincipal UserAccount currentUser,
            @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(eventService.drafts(currentUser, pageable));
    }

    /** Publishes a draft (T57b, Q-4): 422 with {@code missing} when it lacks meeting point, distance, level or terrain. */
    @PostMapping("/{eventId}/publish")
    public ResponseEntity<EventDetailsDto> publishEvent(
            @AuthenticationPrincipal UserAccount currentUser,
            @PathVariable UUID eventId) {
        return ResponseEntity.ok(eventService.publish(eventId, currentUser));
    }

    /** T69a: {@code origin} (Inicio, mapa, enlace...) only on the first load of the page, which is what is measured. */
    @GetMapping("/{eventId}")
    public ResponseEntity<EventDetailsDto> getEvent(
            @AuthenticationPrincipal UserAccount currentUser,
            @PathVariable UUID eventId,
            @RequestParam(required = false) String origin) {
        return ResponseEntity.ok(eventService.get(eventId, currentUser, EventOrigin.parse(origin)));
    }

    /** T69a: she shared its link (share sheet, copied or WhatsApp). Only measured; 404 if she cannot see it. */
    @PostMapping("/{eventId}/shared")
    public ResponseEntity<Void> eventShared(
            @AuthenticationPrincipal UserAccount currentUser,
            @PathVariable UUID eventId,
            @RequestParam(required = false) String channel) {
        eventService.shared(eventId, currentUser, ShareChannel.parse(channel));
        return ResponseEntity.noContent().build();
    }

    /** "Add to calendar" (T21): an iCalendar file the calendar apps open. Same visibility as the event itself. */
    @GetMapping(value = "/{eventId}.ics", produces = "text/calendar;charset=UTF-8")
    public ResponseEntity<String> getEventCalendar(
            @AuthenticationPrincipal UserAccount currentUser,
            @PathVariable UUID eventId) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"quedada.ics\"")
                .body(eventService.calendar(eventId, currentUser));
    }

    /** The chat of the quedada (T21): only for people who are going; 404 for everybody else. */
    @GetMapping("/{eventId}/chat")
    public ResponseEntity<EventChatDto> getEventChat(
            @AuthenticationPrincipal UserAccount currentUser,
            @PathVariable UUID eventId) {
        return ResponseEntity.ok(eventChatService.open(eventId, currentUser));
    }

    @PatchMapping("/{eventId}")
    public ResponseEntity<EventDetailsDto> updateEvent(
            @AuthenticationPrincipal UserAccount currentUser,
            @PathVariable UUID eventId,
            @RequestBody JsonNode body) {
        // The raw JSON tells an absent field (no change) from an explicit null (clears it), D-020
        return ResponseEntity.ok(eventService.update(eventId, updateEventReader.read(body), currentUser));
    }

    @PostMapping("/{eventId}/cancel")
    public ResponseEntity<EventDetailsDto> cancelEvent(
            @AuthenticationPrincipal UserAccount currentUser,
            @PathVariable UUID eventId,
            @Valid @RequestBody(required = false) CancelEventDto request) {
        return ResponseEntity.ok(eventService.cancel(eventId, request != null ? request.reason() : null, currentUser));
    }

    @PostMapping("/{eventId}/join")
    public ResponseEntity<EventDetailsDto> joinEvent(
            @AuthenticationPrincipal UserAccount currentUser,
            @PathVariable UUID eventId,
            @RequestParam(required = false) String origin) {
        return ResponseEntity.ok(eventService.join(eventId, currentUser, EventOrigin.parse(origin)));
    }

    // T62a: «Puede que sí»
    @PostMapping("/{eventId}/maybe")
    public ResponseEntity<EventDetailsDto> maybeEvent(
            @AuthenticationPrincipal UserAccount currentUser,
            @PathVariable UUID eventId,
            @RequestParam(required = false) String origin) {
        return ResponseEntity.ok(eventService.maybe(eventId, currentUser, EventOrigin.parse(origin)));
    }

    /** T79a (D-063): «¿Fuiste?», her own answer. */
    @PutMapping("/{eventId}/attendance")
    public ResponseEntity<EventDetailsDto> markMyAttendance(
            @AuthenticationPrincipal UserAccount currentUser,
            @PathVariable UUID eventId,
            @Valid @RequestBody AttendanceDto request) {
        return ResponseEntity.ok(eventService.markMyAttendance(eventId, request.attended(), currentUser));
    }

    /** T79a (D-063.2): the organizer (or the captains, if signed) marks whether someone went. */
    @PutMapping("/{eventId}/attendees/{username}/attendance")
    public ResponseEntity<Void> markAttendance(
            @AuthenticationPrincipal UserAccount currentUser,
            @PathVariable UUID eventId,
            @PathVariable String username,
            @Valid @RequestBody AttendanceDto request) {
        eventService.markAttendance(eventId, username, request.attended(), currentUser);
        return ResponseEntity.noContent().build();
    }

    /** T87a (D-067.1): the organizer chooses the host among the people going (or herself); null leaves it without one. */
    @PutMapping("/{eventId}/host")
    public ResponseEntity<EventDetailsDto> setHost(
            @AuthenticationPrincipal UserAccount currentUser,
            @PathVariable UUID eventId,
            @Valid @RequestBody io.github.yagogefaell.asaltamontes.event.dto.EventHostDto request) {
        return ResponseEntity.ok(eventService.setHost(eventId, request.username(), currentUser));
    }

    /** T88: «Avisar a las apuntadas»: a template (and a short line) to the chat and, as a push, to the people going. */
    @PostMapping("/{eventId}/notices")
    public ResponseEntity<io.github.yagogefaell.asaltamontes.event.dto.EventNoticeResultDto> sendNotice(
            @AuthenticationPrincipal UserAccount currentUser,
            @PathVariable UUID eventId,
            @Valid @RequestBody io.github.yagogefaell.asaltamontes.event.dto.EventNoticeDto request) {
        return ResponseEntity.ok(eventNoticeService.send(eventId, request, currentUser));
    }

    @PostMapping("/{eventId}/leave")
    public ResponseEntity<EventDetailsDto> leaveEvent(
            @AuthenticationPrincipal UserAccount currentUser,
            @PathVariable UUID eventId,
            @RequestParam(required = false) String origin) {
        EventDetailsDto left = eventService.leave(eventId, currentUser, EventOrigin.parse(origin));
        return left == null ? ResponseEntity.noContent().build() : ResponseEntity.ok(left);
    }

    @GetMapping("/{eventId}/attendees")
    public ResponseEntity<Page<EventAttendeeDto>> getAttendees(
            @AuthenticationPrincipal UserAccount currentUser,
            @PathVariable UUID eventId,
            @RequestParam(required = false) AttendeeStatus status,
            @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(eventService.getAttendees(eventId, status, currentUser, pageable));
    }
}
