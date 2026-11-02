package io.github.yagogefaell.asaltamontes.infrastructure.metrics;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.messaging.Message;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.messaging.SessionConnectedEvent;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

class BusinessMetricsTest {

    private final SimpleMeterRegistry registry = new SimpleMeterRegistry();
    private final BusinessMetrics metrics = new BusinessMetrics(registry);
    private final Message<byte[]> message = MessageBuilder.withPayload(new byte[0]).build();

    private double gauge() {
        return registry.get("asaltamontes.websocket.sessions.active").gauge().value();
    }

    @Test
    void gauge_risesAndFalls() {
        metrics.onConnected(new SessionConnectedEvent(this, message));
        metrics.onConnected(new SessionConnectedEvent(this, message));
        assertThat(gauge()).isEqualTo(2);

        metrics.onDisconnect(new SessionDisconnectEvent(this, message, "s1", CloseStatus.NORMAL));
        assertThat(gauge()).isEqualTo(1);
    }

    @Test
    void gauge_neverGoesNegative() {
        metrics.onDisconnect(new SessionDisconnectEvent(this, message, "s1", CloseStatus.NORMAL));

        assertThat(gauge()).isZero();
    }

    @Test
    void messageCounter_countsSentMessages() {
        metrics.onMessageSent(null);
        metrics.onMessageSent(null);

        assertThat(registry.get("asaltamontes.messages.sent").counter().count()).isEqualTo(2);
    }
}
