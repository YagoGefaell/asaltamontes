package io.github.yagogefaell.asaltamontes.event.controller;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import io.github.yagogefaell.asaltamontes.common.exceptions.BadRequestException;
import io.github.yagogefaell.asaltamontes.common.i18n.MessageKey;
import io.github.yagogefaell.asaltamontes.event.dto.CancelEventDto;
import io.github.yagogefaell.asaltamontes.event.dto.EventDetailsDto;
import io.github.yagogefaell.asaltamontes.event.service.EventSeriesService;
import io.github.yagogefaell.asaltamontes.event.service.EventSeriesService.SeriesChanges;
import io.github.yagogefaell.asaltamontes.event.service.UpdateEventReader;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * The series of an occurrence (T80a, D-065), reached through the occurrence: whoever can see it, join it or edit it can
 * do the same with its series. 404 when the event does not repeat. Each answers with the detail of that occurrence.
 */
@RestController
@RequestMapping("/api/events/{eventId}/series")
@RequiredArgsConstructor
public class EventSeriesController {

    private final EventSeriesService seriesService;
    private final UpdateEventReader updateEventReader;

    /** «Apuntarme a todas»: every occurrence still to start and the ones to come. */
    @PostMapping("/join")
    public ResponseEntity<EventDetailsDto> joinSeries(
            @AuthenticationPrincipal UserAccount currentUser,
            @PathVariable UUID eventId) {
        return ResponseEntity.ok(seriesService.join(eventId, currentUser));
    }

    /** Out of the series and of every occurrence still to start. 204 when a block hides the event from her. */
    @PostMapping("/leave")
    public ResponseEntity<EventDetailsDto> leaveSeries(
            @AuthenticationPrincipal UserAccount currentUser,
            @PathVariable UUID eventId) {
        EventDetailsDto details = seriesService.leave(eventId, currentUser);
        return details == null ? ResponseEntity.noContent().build() : ResponseEntity.ok(details);
    }

    /** T80c: «Sí» to «¿Sigues en la serie?». 409 when she is no longer in it. «Salir» is {@code /leave}. */
    @PostMapping("/stay")
    public ResponseEntity<EventDetailsDto> staySeries(
            @AuthenticationPrincipal UserAccount currentUser,
            @PathVariable UUID eventId) {
        return ResponseEntity.ok(seriesService.stay(eventId, currentUser));
    }

    /**
     * PATCH of the series (D-020): the fields of an event but its date, plus {@code time} ("19:30", local to the series),
     * {@code endsOn} (a date, or null for no end) and {@code host} (T80b: the username of its organizer or of a member of
     * the series, or null for none; set in the occurrences to come where she is going).
     */
    @PatchMapping
    public ResponseEntity<EventDetailsDto> updateSeries(
            @AuthenticationPrincipal UserAccount currentUser,
            @PathVariable UUID eventId,
            @RequestBody JsonNode body) {
        if (body == null || !body.isObject() || body.isEmpty()) {
            throw new BadRequestException(MessageKey.of("error.nothingToChange"));
        }
        ObjectNode fields = ((ObjectNode) body).deepCopy();
        JsonNode time = fields.remove("time");
        boolean hasEndsOn = fields.has("endsOn");
        JsonNode endsOn = fields.remove("endsOn");
        boolean hasHost = fields.has("host");
        JsonNode host = fields.remove("host");
        if (host != null && !host.isNull() && !host.isTextual()) {
            throw new BadRequestException(MessageKey.of("event.series.host.byUsername"));
        }
        SeriesChanges changes = new SeriesChanges(updateEventReader.read(fields), parseTime(time), hasEndsOn,
                parseDate(endsOn), hasHost, host == null || host.isNull() ? null : host.asText());
        return ResponseEntity.ok(seriesService.update(eventId, changes, currentUser));
    }

    /** No more occurrences; the ones still to start are cancelled. */
    @PostMapping("/cancel")
    public ResponseEntity<EventDetailsDto> cancelSeries(
            @AuthenticationPrincipal UserAccount currentUser,
            @PathVariable UUID eventId,
            @Valid @RequestBody(required = false) CancelEventDto request) {
        return ResponseEntity.ok(seriesService.cancel(eventId, request != null ? request.reason() : null, currentUser));
    }

    private static LocalTime parseTime(JsonNode node) {
        if (node == null) {
            return null;
        }
        try {
            if (node.isTextual()) {
                return LocalTime.parse(node.asText());
            }
        } catch (DateTimeParseException e) {
            // the 400 below
        }
        throw new BadRequestException(MessageKey.of("event.series.time.invalid"));
    }

    private static LocalDate parseDate(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        try {
            if (node.isTextual()) {
                return LocalDate.parse(node.asText());
            }
        } catch (DateTimeParseException e) {
            // the 400 below
        }
        throw new BadRequestException(MessageKey.of("event.series.until.invalid"));
    }
}
