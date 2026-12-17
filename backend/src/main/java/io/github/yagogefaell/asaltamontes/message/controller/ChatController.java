package io.github.yagogefaell.asaltamontes.message.controller;

import io.github.yagogefaell.asaltamontes.common.exceptions.BadRequestException;
import io.github.yagogefaell.asaltamontes.common.exceptions.ConflictException;
import io.github.yagogefaell.asaltamontes.common.exceptions.ForbiddenException;
import io.github.yagogefaell.asaltamontes.common.exceptions.NotFoundException;
import io.github.yagogefaell.asaltamontes.common.exceptions.TooManyRequestsException;
import io.github.yagogefaell.asaltamontes.infrastructure.ratelimit.UserActionLimiter;
import io.github.yagogefaell.asaltamontes.message.dto.ChatErrorDto;
import io.github.yagogefaell.asaltamontes.message.dto.ChatReadEventDto;
import io.github.yagogefaell.asaltamontes.message.dto.PresenceCommandDto;
import io.github.yagogefaell.asaltamontes.message.dto.SendMessageCommandDto;
import io.github.yagogefaell.asaltamontes.message.service.MessageService;
import io.github.yagogefaell.asaltamontes.push.service.AppPresence;

import java.security.Principal;

import org.springframework.messaging.converter.MessageConversionException;
import org.springframework.messaging.handler.annotation.MessageExceptionHandler;
import org.springframework.messaging.handler.invocation.MethodArgumentResolutionException;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.annotation.SendToUser;
import org.springframework.stereotype.Controller;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Controller
public class ChatController {

    private final MessageService messageService;
    private final AppPresence presence;
    private final UserActionLimiter limiter;

    public ChatController(MessageService messageService, AppPresence presence, UserActionLimiter limiter) {
        this.messageService = messageService;
        this.presence = presence;
        this.limiter = limiter;
    }

    /**
     * Every send counts against the per-user chat limit (BUG-189), also the ones that end in an error, and before any
     * read of the database. Here and not in the service, so server-side senders (the dev seeder) are not limited.
     */
    @MessageMapping("/chat.send")
    public void processMessage(@Payload SendMessageCommandDto command, Principal principal) {
        Long userId = userId(principal);
        limiter.chatMessage(userId);
        messageService.processIncomingMessage(
                command.conversationId(),
                userId,
                command.content()
        );
    }

    @MessageMapping("/chat.read")
    public void processReadReceipt(@Payload ChatReadEventDto message, Principal principal) {
        messageService.markConversationAsRead(message.conversationId(), userId(principal));
    }

    /**
     * The client says whether the app is visible and which chat it has open (T49a, D-046). It only feeds the push
     * decision about her own devices: it is not stored, answered or shared with anyone, and the chat id is not checked
     * (claiming a chat only silences her own pushes of it).
     */
    @MessageMapping("/presence")
    public void processPresence(@Payload PresenceCommandDto command, Principal principal, SimpMessageHeaderAccessor headers) {
        presence.report(userId(principal), headers.getSessionId(), command.visible(), command.conversationId());
    }

    /** The WebSocket principal's name is the user id (see WebSocketJwtInterceptor). */
    private static Long userId(Principal principal) {
        return Long.valueOf(principal.getName());
    }

    /** Errors in the handlers above go back to the sender's session instead of being lost. */
    @MessageExceptionHandler({ BadRequestException.class, ForbiddenException.class, NotFoundException.class, ConflictException.class,
            TooManyRequestsException.class })
    @SendToUser(destinations = "/queue/errors", broadcast = false)
    public ChatErrorDto handleDomainError(RuntimeException ex) {
        return new ChatErrorDto(ex.getMessage());
    }

    /** A payload that does not parse (e.g. a conversationId that is not a UUID): the sender's mistake, not a server error. */
    @MessageExceptionHandler({ MessageConversionException.class, MethodArgumentResolutionException.class })
    @SendToUser(destinations = "/queue/errors", broadcast = false)
    public ChatErrorDto handleMalformedPayload(Exception ex) {
        return new ChatErrorDto("Mensaje no válido");
    }

    @MessageExceptionHandler
    @SendToUser(destinations = "/queue/errors", broadcast = false)
    public ChatErrorDto handleUnexpectedError(Exception ex) {
        log.error("Unexpected error handling a chat message", ex);
        return new ChatErrorDto("No se ha podido procesar el mensaje");
    }
}
