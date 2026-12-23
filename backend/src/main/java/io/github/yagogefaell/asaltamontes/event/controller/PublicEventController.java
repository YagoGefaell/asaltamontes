package io.github.yagogefaell.asaltamontes.event.controller;

import java.time.Duration;
import java.util.UUID;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import io.github.yagogefaell.asaltamontes.common.exceptions.NotFoundException;
import io.github.yagogefaell.asaltamontes.common.i18n.MessageKey;
import io.github.yagogefaell.asaltamontes.event.dto.PublicEventDto;
import io.github.yagogefaell.asaltamontes.event.service.PublicEventPage;
import io.github.yagogefaell.asaltamontes.event.service.PublicEventService;
import io.github.yagogefaell.asaltamontes.infrastructure.ratelimit.ClientIp;
import io.github.yagogefaell.asaltamontes.infrastructure.ratelimit.UserActionLimiter;
import lombok.RequiredArgsConstructor;

/**
 * T60a: a shared link of a public event works without a session. {@code /api/public/events/{id}} is the reduced data;
 * {@code /q/{id}} is the page a link preview (WhatsApp) reads, with its Open Graph tags already written. Both limited per
 * IP and cached for a minute. Anything that is not public is the same 404.
 */
@RestController
@RequiredArgsConstructor
public class PublicEventController {

    private static final CacheControl SHORT = CacheControl.maxAge(Duration.ofMinutes(1)).cachePublic();
    private static final MediaType HTML = new MediaType("text", "html", java.nio.charset.StandardCharsets.UTF_8);

    private final PublicEventService publicEvents;
    private final PublicEventPage page;
    private final UserActionLimiter limiter;

    @GetMapping("/api/public/events/{eventId}")
    public ResponseEntity<PublicEventDto> get(@PathVariable UUID eventId) {
        String ip = ClientIp.current();
        limiter.publicEventRead(ip);
        PublicEventDto event = publicEvents.open(eventId, ip == null ? null : ClientIp.key(ip)).orElseThrow(() -> new NotFoundException(MessageKey.of("event.notFound")));
        return ResponseEntity.ok().cacheControl(SHORT).body(event);
    }

    @GetMapping(value = "/q/{eventId}", produces = "text/html;charset=UTF-8")
    public ResponseEntity<String> page(@PathVariable String eventId) {
        limiter.publicEventRead(ClientIp.current());
        UUID id;
        try {
            id = UUID.fromString(eventId);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).contentType(HTML).body(page.notFound());
        }
        return publicEvents.find(id)
                .map(event -> ResponseEntity.ok().cacheControl(SHORT).contentType(HTML).body(page.of(event)))
                .orElseGet(() -> ResponseEntity.status(HttpStatus.NOT_FOUND).contentType(HTML).body(page.notFound()));
    }
}
