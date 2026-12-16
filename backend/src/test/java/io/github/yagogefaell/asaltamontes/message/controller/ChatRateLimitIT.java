package io.github.yagogefaell.asaltamontes.message.controller;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Type;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.messaging.converter.MappingJackson2MessageConverter;
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.test.context.TestPropertySource;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;

import io.github.yagogefaell.asaltamontes.message.dto.ChatErrorDto;
import io.github.yagogefaell.asaltamontes.message.dto.SendMessageCommandDto;
import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;

/** BUG-189: messages sent over the socket to a private chat, group or community chat are limited per user. */
@TestPropertySource(properties = {
        "asaltamontes.rate-limit.enabled=true",
        "asaltamontes.rate-limit.chat-messages-per-minute=3"})
class ChatRateLimitIT extends AbstractIntegrationTest {

    @LocalServerPort
    private int port;

    private static final String COUNT = "select count(*) from messages m join conversations c on c.id = m.conversation_id where c.public_id = ?";

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void overTheLimit_theMessageIsNotSavedAndTheSenderGetsAnError_otherUsersStillWrite() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        UUID chat = testData.createPrivateConversation(ana, bea);

        StompSession session = connectAs(ana);
        BlockingQueue<ChatErrorDto> errors = subscribeToErrors(session);
        for (int i = 0; i < 4; i++) {
            session.send("/app/chat.send", new SendMessageCommandDto(chat, "mensaje " + i));
        }

        ChatErrorDto error = errors.poll(5, TimeUnit.SECONDS);
        assertThat(error).isNotNull();
        assertThat(error.detail()).startsWith("Demasiadas peticiones");
        // The inbound channel runs sends in parallel: wait for the three allowed ones
        assertThat(settledCount(chat, 3)).isEqualTo(3);
        session.disconnect();

        // The limit is per user: the other side of the chat still writes
        StompSession other = connectAs(bea);
        BlockingQueue<ChatErrorDto> otherErrors = subscribeToErrors(other);
        other.send("/app/chat.send", new SendMessageCommandDto(chat, "hola"));
        assertThat(otherErrors.poll(1, TimeUnit.SECONDS)).isNull();
        assertThat(settledCount(chat, 4)).isEqualTo(4);
        other.disconnect();
    }

    /** Waits until the chat has the expected messages, then a little longer so an extra one would show up. */
    private long settledCount(UUID chat, long expected) throws InterruptedException {
        for (int i = 0; i < 50 && jdbc.queryForObject(COUNT, Long.class, chat) < expected; i++) {
            Thread.sleep(100);
        }
        Thread.sleep(300);
        return jdbc.queryForObject(COUNT, Long.class, chat);
    }

    private BlockingQueue<ChatErrorDto> subscribeToErrors(StompSession session) throws InterruptedException {
        BlockingQueue<ChatErrorDto> errors = new LinkedBlockingQueue<>();
        session.subscribe("/user/queue/errors", new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return ChatErrorDto.class;
            }

            @Override
            public void handleFrame(StompHeaders headers, Object payload) {
                errors.add((ChatErrorDto) payload);
            }
        });
        // Let the subscription reach the broker before sending
        Thread.sleep(300);
        return errors;
    }

    private StompSession connectAs(UserAccount user) throws Exception {
        WebSocketStompClient client = new WebSocketStompClient(new StandardWebSocketClient());
        client.setMessageConverter(new MappingJackson2MessageConverter());

        WebSocketHttpHeaders handshakeHeaders = new WebSocketHttpHeaders();
        handshakeHeaders.setOrigin("http://localhost");
        StompHeaders connectHeaders = new StompHeaders();
        connectHeaders.add("Authorization", "Bearer " + auth.loginAs(user));

        return client.connectAsync("ws://localhost:" + port + "/ws-asaltamontes", handshakeHeaders, connectHeaders,
                        new StompSessionHandlerAdapter() { })
                .get(5, TimeUnit.SECONDS);
    }
}
