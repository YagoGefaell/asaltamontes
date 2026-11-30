package io.github.yagogefaell.asaltamontes.push;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.messaging.simp.user.SimpUserRegistry;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import io.github.yagogefaell.asaltamontes.message.service.MessageService;
import io.github.yagogefaell.asaltamontes.push.service.AppPresence;
import io.github.yagogefaell.asaltamontes.push.service.PushMessage;
import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.support.StompTestClient;
import io.github.yagogefaell.asaltamontes.support.StompTestClient.Connection;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;

/**
 * T49a, BUG-143, D-046: a push is only left out when she is looking at it. "Visible" and "this chat open" come from the
 * presence her client reports over STOMP; a session that is hidden, silent or dead does not count. Each test uses its
 * own users and devices, and a recipient with no session (the control) tells when the decision about the others has
 * been made.
 */
class PushPresenceIT extends AbstractIntegrationTest {

    private static final String KEY = "BNcRdreALRFXTkOOUHK1EtK2wtaz5Ry4YfYCA_0QTpQtUbVlUls0VJXg7A8u-Ts1XbjhazAkj7I99e8QcYP7DkM";
    private static final String AUTH = "tBHItJI5svbpez7KI4CCXg";

    @LocalServerPort
    private int port;

    @Autowired private MessageService messageService;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private AppPresence presence;
    @Autowired private SimpUserRegistry userRegistry;

    private String device(UserAccount user) {
        String endpoint = "https://fcm.googleapis.com/fcm/send/" + UUID.randomUUID();
        jdbc.update("INSERT INTO push_devices (public_id, user_id, channel, token, p256dh, auth, platform, label) "
                + "VALUES (?, ?, 'WEB_PUSH', ?, ?, ?, 'WEB', 'test')", UUID.randomUUID(), user.getId(), endpoint, KEY, AUTH);
        return endpoint;
    }

    private List<PushMessage> messagesOf(String token) {
        return pushes.sentTo(token).stream().filter(p -> p.kind().equals("message")).toList();
    }

    private void awaitMessages(String token, int count) {
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertThat(messagesOf(token)).hasSize(count));
    }

    private void awaitPush(String token, int count) {
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertThat(pushes.sentTo(token)).hasSize(count));
    }

    private Connection connect(UserAccount user) throws Exception {
        return new StompTestClient(port, objectMapper).connect("Bearer " + auth.loginAs(user));
    }

    private static Map<String, Object> presenceBody(boolean visible, UUID chat) {
        return chat == null ? Map.of("visible", visible) : Map.of("visible", visible, "conversationId", chat.toString());
    }

    /** Reports visible (with the chat open, if any) and waits until the server has it. */
    private void showApp(Connection connection, UserAccount user, UUID openChat) {
        connection.send("/app/presence", presenceBody(true, openChat));
        await().atMost(Duration.ofSeconds(5)).until(() -> presence.isVisible(user.getId())
                && (openChat == null || presence.isViewingChat(user.getId(), openChat)));
    }

    /** Reports hidden after having been visible, and waits until the server has it. */
    private void hideApp(Connection connection, UserAccount user) {
        showApp(connection, user, null);
        connection.send("/app/presence", presenceBody(false, null));
        await().atMost(Duration.ofSeconds(5)).until(() -> !presence.isVisible(user.getId()));
    }

    // ---- chat messages ----

    @Test
    void aHiddenSession_doesNotStopTheChatPush() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount hidden = testData.createUser();
        UUID chat = testData.createGroup(ana, hidden);
        String hiddenDevice = device(hidden);
        Connection connection = connect(hidden);
        try {
            hideApp(connection, hidden);

            messageService.processIncomingMessage(chat, ana.getId(), "hola");

            awaitMessages(hiddenDevice, 1);
        } finally {
            connection.disconnect();
        }
    }

    @Test
    void aSessionThatNeverReportedAnything_countsAsHidden() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount silent = testData.createUser();
        UUID chat = testData.createGroup(ana, silent);
        String silentDevice = device(silent);
        Connection connection = connect(silent);
        try {
            messageService.processIncomingMessage(chat, ana.getId(), "hola");

            awaitMessages(silentDevice, 1);
        } finally {
            connection.disconnect();
        }
    }

    @Test
    void aVisibleSessionOnAnotherChatOrScreen_getsNoChatPush_onAnyDevice() throws Exception {
        // D-048: with the app in front of her the message arrives as a banner over the WebSocket (T55b)
        UserAccount ana = testData.createUser();
        UserAccount viewer = testData.createUser();
        UserAccount control = testData.createUser();
        UUID chat = testData.createGroup(ana, viewer, control);
        UUID otherChat = testData.createGroup(ana, viewer);
        String viewerDevice = device(viewer);
        String otherDevice = device(viewer);
        String controlDevice = device(control);
        Connection connection = connect(viewer);
        try {
            showApp(connection, viewer, otherChat);
            messageService.processIncomingMessage(chat, ana.getId(), "en otro chat");
            awaitMessages(controlDevice, 1);

            // Visible on a screen with no chat open
            connection.send("/app/presence", presenceBody(true, null));
            await().atMost(Duration.ofSeconds(5)).until(() -> !presence.isViewingChat(viewer.getId(), otherChat));
            messageService.processIncomingMessage(chat, ana.getId(), "en inicio");
            awaitMessages(controlDevice, 2);

            assertThat(messagesOf(viewerDevice)).isEmpty();
            assertThat(messagesOf(otherDevice)).isEmpty();
        } finally {
            connection.disconnect();
        }
    }

    @Test
    void aVisibleSessionWithThatChatOpen_isNotPushed_evenIfHerOtherDeviceIsHidden() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount viewer = testData.createUser();
        UserAccount control = testData.createUser();
        UUID chat = testData.createGroup(ana, viewer, control);
        String viewerDevice = device(viewer);
        String controlDevice = device(control);
        Connection laptop = connect(viewer);
        Connection phone = connect(viewer);
        try {
            showApp(laptop, viewer, chat);
            phone.send("/app/presence", presenceBody(false, null)); // another session: it must not erase the laptop's report
            Thread.sleep(300);
            assertThat(presence.isViewingChat(viewer.getId(), chat)).isTrue();

            messageService.processIncomingMessage(chat, ana.getId(), "hola");

            awaitMessages(controlDevice, 1);
            assertThat(messagesOf(viewerDevice)).isEmpty();
        } finally {
            phone.disconnect();
            laptop.disconnect();
        }
    }

    @Test
    void onceTheVisibleSessionCloses_thePushComesBack() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount viewer = testData.createUser();
        UUID chat = testData.createGroup(ana, viewer);
        String viewerDevice = device(viewer);
        Connection connection = connect(viewer);
        showApp(connection, viewer, chat);
        connection.disconnect();

        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
            messageService.processIncomingMessage(chat, ana.getId(), "otra vez");
            assertThat(messagesOf(viewerDevice)).isNotEmpty();
        });
    }

    // ---- notifications ----

    @Test
    void aNotification_isNotPushedWhileAVisibleSessionExists_butIsWhenItIsHidden() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount visible = testData.createUser();
        UserAccount hidden = testData.createUser();
        String visibleDevice = device(visible);
        String hiddenDevice = device(hidden);
        Connection visibleConnection = connect(visible);
        Connection hiddenConnection = connect(hidden);
        try {
            showApp(visibleConnection, visible, null);
            hideApp(hiddenConnection, hidden);

            // Creating the group notifies both of them (ADDED_TO_GROUP)
            testData.createGroup(ana, visible, hidden);

            awaitPush(hiddenDevice, 1);
            assertThat(pushes.sentTo(visibleDevice)).isEmpty();
        } finally {
            visibleConnection.disconnect();
            hiddenConnection.disconnect();
        }
    }

    // ---- what a client can do with the presence ----

    @Test
    void claimingAChatOnlySilencesHerOwnPushes() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount liar = testData.createUser();
        UserAccount other = testData.createUser();
        UUID chat = testData.createGroup(ana, other);
        String otherDevice = device(other);
        Connection connection = connect(liar);
        try {
            showApp(connection, liar, chat); // she is not even in that chat

            messageService.processIncomingMessage(chat, ana.getId(), "hola");

            awaitMessages(otherDevice, 1);
        } finally {
            connection.disconnect();
        }
    }

    // ---- heartbeats (BUG-143) ----

    /** A client that agrees on heartbeats and then goes silent, like a PWA frozen by iOS, is dropped in under a minute (before: an hour). */
    @Test
    void aSilentSession_isDroppedFromTheRegistryInUnderFortySeconds() throws Exception {
        UserAccount user = testData.createUser();
        CompletableFuture<String> connected = new CompletableFuture<>();
        CompletableFuture<CloseStatus> closed = new CompletableFuture<>();
        WebSocketHttpHeaders headers = new WebSocketHttpHeaders();
        headers.setOrigin("http://localhost");
        WebSocketSession socket = new StandardWebSocketClient().execute(new TextWebSocketHandler() {
            @Override
            protected void handleTextMessage(WebSocketSession session, TextMessage message) {
                if (message.getPayload().startsWith("CONNECTED")) {
                    connected.complete(message.getPayload());
                }
            }

            @Override
            public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
                closed.complete(status);
            }
        }, headers, URI.create("ws://localhost:" + port + "/ws-asaltamontes")).get(5, TimeUnit.SECONDS);
        socket.sendMessage(new TextMessage("CONNECT\naccept-version:1.2\nheart-beat:10000,10000\nAuthorization:Bearer "
                + auth.loginAs(user) + "\n\n\0"));

        assertThat(connected.get(5, TimeUnit.SECONDS)).contains("heart-beat:10000,10000");
        assertThat(userRegistry.getUser(String.valueOf(user.getId()))).isNotNull();

        // Not a single frame or heartbeat from here on
        // The broker gives up after three missed intervals (30 s), checked every 10 s: between 30 and 40 s
        await().atMost(Duration.ofSeconds(45)).until(() -> userRegistry.getUser(String.valueOf(user.getId())) == null);
        assertThat(closed.get(5, TimeUnit.SECONDS)).isNotNull();
    }
}
