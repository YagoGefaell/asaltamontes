package io.github.yagogefaell.asaltamontes.infrastructure.metrics;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;

import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.support.StompTestClient;
import io.github.yagogefaell.asaltamontes.support.StompTestClient.Connection;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import io.micrometer.core.instrument.MeterRegistry;

/** The WebSocket gauge goes up when a session connects and down when it disconnects. */
class WebSocketSessionsMetricIT extends AbstractIntegrationTest {

    @LocalServerPort
    private int port;

    @Autowired
    private MeterRegistry registry;

    private double sessions() {
        return registry.get("asaltamontes.websocket.sessions.active").gauge().value();
    }

    private void awaitSessions(double expected) throws InterruptedException {
        long deadline = System.nanoTime() + Duration.ofSeconds(5).toNanos();
        while (sessions() != expected && System.nanoTime() < deadline) {
            Thread.sleep(50);
        }
        assertThat(sessions()).isEqualTo(expected);
    }

    @Test
    void gauge_followsConnectAndDisconnect() throws Exception {
        UserAccount user = testData.createUser();
        Thread.sleep(300); // let sessions closed by previous tests settle
        double before = sessions();

        Connection connection = new StompTestClient(port, objectMapper).connect("Bearer " + auth.loginAs(user));
        awaitSessions(before + 1);

        connection.disconnect();
        awaitSessions(before);
    }
}
