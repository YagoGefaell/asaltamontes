package io.github.yagogefaell.asaltamontes.message.controller;

import io.github.yagogefaell.asaltamontes.common.exceptions.BadRequestException;
import io.github.yagogefaell.asaltamontes.common.exceptions.ConflictException;
import io.github.yagogefaell.asaltamontes.common.exceptions.ForbiddenException;
import io.github.yagogefaell.asaltamontes.common.exceptions.NotFoundException;
import io.github.yagogefaell.asaltamontes.common.exceptions.LocalizedException;
import io.github.yagogefaell.asaltamontes.common.exceptions.TooManyRequestsException;
import io.github.yagogefaell.asaltamontes.common.i18n.ServerMessages;
import io.github.yagogefaell.asaltamontes.infrastructure.ratelimit.UserActionLimiter;
import io.github.yagogefaell.asaltamontes.message.dto.ChatErrorDto;
import io.github.yagogefaell.asaltamontes.message.dto.ChatReadEventDto;
import io.github.yagogefaell.asaltamontes.message.dto.PresenceCommandDto;
import io.github.yagogefaell.asaltamontes.message.dto.SendMessageCommandDto;
import io.github.yagogefaell.asaltamontes.message.service.MessageService;
import io.github.yagogefaell.asaltamontes.push.service.AppPresence;
import io.github.yagogefaell.asaltamontes.user.repository.UserProfileRepository;

import java.security.Principal;
import java.util.Locale;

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
    private final UserProfileRepository profiles;

    public ChatController(MessageService messageService, AppPresence presence, UserActionLimiter limiter,
            UserProfileRepository profiles) {
        this.messageService = messageService;
        this.presence = presence;
        this.limiter = limiter;
        this.profiles = profiles;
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
    public ChatErrorDto handleDomainError(LocalizedException ex, Principal principal) {
        return new ChatErrorDto(ex.getMessageKey() == null ? ex.getMessage() : ServerMessages.get(locale(principal), ex.getMessageKey()));
    }

    /** A payload that does not parse (e.g. a conversationId that is not a UUID): the sender's mistake, not a server error. */
    @MessageExceptionHandler({ MessageConversionException.class, MethodArgumentResolutionException.class })
    @SendToUser(destinations = "/queue/errors", broadcast = false)
    public ChatErrorDto handleMalformedPayload(Exception ex, Principal principal) {
        return new ChatErrorDto(ServerMessages.get(locale(principal), "message.invalid"));
    }

    @MessageExceptionHandler
    @SendToUser(destinations = "/queue/errors", broadcast = false)
    public ChatErrorDto handleUnexpectedError(Exception ex, Principal principal) {
        log.error("Unexpected error handling a chat message", ex);
        return new ChatErrorDto(ServerMessages.get(locale(principal), "message.processFailed"));
    }

    /**
     * A STOMP frame has no Accept-Language: the errors go in the language saved in her account (T131c), as push does;
     * none, or any trouble reading it, is Spanish.
     */
    private Locale locale(Principal principal) {
        if (principal == null) {
            return ServerMessages.DEFAULT;
        }
        try {
            return ServerMessages.locale(profiles.findLocale(userId(principal)).orElse(null));
        } catch (RuntimeException e) {
            return ServerMessages.DEFAULT;
        }
    }
}
