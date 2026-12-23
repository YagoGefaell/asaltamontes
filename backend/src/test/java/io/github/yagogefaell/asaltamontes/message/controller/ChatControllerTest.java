package io.github.yagogefaell.asaltamontes.message.controller;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.security.Principal;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import io.github.yagogefaell.asaltamontes.common.exceptions.TooManyRequestsException;
import io.github.yagogefaell.asaltamontes.infrastructure.ratelimit.UserActionLimiter;
import io.github.yagogefaell.asaltamontes.message.dto.SendMessageCommandDto;
import io.github.yagogefaell.asaltamontes.message.service.MessageService;
import io.github.yagogefaell.asaltamontes.push.service.AppPresence;
import io.github.yagogefaell.asaltamontes.user.repository.UserProfileRepository;

/** BUG-189: /chat.send is limited per user before the message is processed. */
class ChatControllerTest {

    private final MessageService messageService = mock(MessageService.class);
    private final UserActionLimiter limiter = mock(UserActionLimiter.class);
    private final ChatController controller = new ChatController(messageService, mock(AppPresence.class), limiter,
            mock(UserProfileRepository.class));
    private final Principal principal = () -> "7";

    @Test
    void send_countsAgainstTheChatLimitOfTheSender() {
        UUID chat = UUID.randomUUID();

        controller.processMessage(new SendMessageCommandDto(chat, "hola"), principal);

        verify(limiter).chatMessage(7L);
        verify(messageService).processIncomingMessage(chat, 7L, "hola");
    }

    @Test
    void overTheLimit_theMessageIsNotProcessed() {
        doThrow(new TooManyRequestsException("Demasiadas peticiones. Vuelve a probar en 30 segundos", 30))
                .when(limiter).chatMessage(7L);

        assertThatThrownBy(() -> controller.processMessage(new SendMessageCommandDto(UUID.randomUUID(), "hola"), principal))
                .isInstanceOf(TooManyRequestsException.class);
        verify(messageService, never()).processIncomingMessage(any(), anyLong(), anyString());
    }
}
