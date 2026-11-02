package io.github.yagogefaell.asaltamontes.infrastructure.metrics;

import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.socket.messaging.SessionConnectedEvent;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;

import io.github.yagogefaell.asaltamontes.message.service.MessageSentEvent;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;

/**
 * The few business metrics worth having on a small server (T27a): open WebSocket sessions and chat messages sent.
 * No labels with user data (low cardinality).
 */
@Component
public class BusinessMetrics {

    private final AtomicInteger activeWebSocketSessions = new AtomicInteger();
    private final Counter messagesSent;

    public BusinessMetrics(MeterRegistry registry) {
        Gauge.builder("asaltamontes.websocket.sessions.active", activeWebSocketSessions, AtomicInteger::get)
                .description("Open STOMP WebSocket sessions")
                .register(registry);
        this.messagesSent = Counter.builder("asaltamontes.messages.sent")
                .description("Chat messages saved")
                .register(registry);
    }

    @EventListener
    public void onConnected(SessionConnectedEvent event) {
        activeWebSocketSessions.incrementAndGet();
    }

    @EventListener
    public void onDisconnect(SessionDisconnectEvent event) {
        // Never below zero (e.g. a disconnect whose CONNECTED was not seen)
        activeWebSocketSessions.updateAndGet(n -> Math.max(0, n - 1));
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onMessageSent(MessageSentEvent event) {
        messagesSent.increment();
    }

    int activeSessions() {
        return activeWebSocketSessions.get();
    }
}
