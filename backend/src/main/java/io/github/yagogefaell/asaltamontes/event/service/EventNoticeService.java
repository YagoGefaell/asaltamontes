package io.github.yagogefaell.asaltamontes.event.service;

import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.yagogefaell.asaltamontes.common.exceptions.ConflictException;
import io.github.yagogefaell.asaltamontes.event.domain.Event;
import io.github.yagogefaell.asaltamontes.event.domain.EventStatus;
import io.github.yagogefaell.asaltamontes.event.dto.EventNoticeDto;
import io.github.yagogefaell.asaltamontes.event.dto.EventNoticeResultDto;
import io.github.yagogefaell.asaltamontes.event.repository.EventRepository;
import io.github.yagogefaell.asaltamontes.infrastructure.ratelimit.UserActionLimiter;
import io.github.yagogefaell.asaltamontes.message.service.EventChatService;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;

/**
 * T88 «Avisar a las apuntadas»: whoever can edit the event (the organizer, or the captains) sends one of the templates.
 * It stays in the event's chat as a system message and reaches the people going as a notification with push, also
 * those who muted the chat. At most {@code perEvent} per event, counted from the chat, so no table is needed.
 */
@Service
public class EventNoticeService {

    private final EventService eventService;
    private final EventRepository eventRepository;
    private final EventChatService eventChat;
    private final ApplicationEventPublisher eventPublisher;
    private final UserActionLimiter limiter;
    private final int perEvent;

    public EventNoticeService(EventService eventService, EventRepository eventRepository, EventChatService eventChat,
            ApplicationEventPublisher eventPublisher, UserActionLimiter limiter,
            @Value("${asaltamontes.events.notices-per-event:3}") int perEvent) {
        this.eventService = eventService;
        this.eventRepository = eventRepository;
        this.eventChat = eventChat;
        this.eventPublisher = eventPublisher;
        this.limiter = limiter;
        this.perEvent = perEvent;
    }

    @Transactional
    public EventNoticeResultDto send(UUID eventPublicId, EventNoticeDto request, UserAccount user) {
        limiter.eventEdit(user.getId());
        // 404 if she cannot see it, 403 if she cannot edit it, 409 if cancelled or over
        Event event = eventService.findEditable(eventPublicId, user);
        if (event.getStatus() == EventStatus.DRAFT) {
            throw new ConflictException("La quedada aún no está publicada");
        }
        // Same lock as join and leave: two notices at once cannot both take the last one
        eventRepository.lockById(event.getId());
        long sent = eventChat.countNotices(event.getId());
        if (sent >= perEvent) {
            throw new ConflictException("Ya has enviado todos los avisos de esta quedada");
        }
        // One line: it goes to a push and a chat bubble
        String note = EventService.blankToNull(request.note() == null ? null : request.note().replaceAll("\\s+", " "));
        eventChat.eventNotice(event, user.getId(), request.template(), note);
        eventPublisher.publishEvent(new EventNoticeSent(event.getId(), user.getId(), request.template(), note));
        return new EventNoticeResultDto((int) Math.max(0, perEvent - sent - 1));
    }
}
