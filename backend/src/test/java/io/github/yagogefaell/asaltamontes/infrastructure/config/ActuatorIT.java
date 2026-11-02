package io.github.yagogefaell.asaltamontes.infrastructure.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.web.server.LocalManagementPort;
import org.springframework.boot.test.web.server.LocalServerPort;

import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;

/**
 * Actuator lives on its own management port (T27a): health there, Prometheus metrics there only, nothing else exposed,
 * and none of it on the public port.
 */
class ActuatorIT extends AbstractIntegrationTest {

    @LocalManagementPort
    private int managementPort;

    @LocalServerPort
    private int serverPort;

    private final HttpClient http = HttpClient.newHttpClient();

    private HttpResponse<String> get(int port, String path) throws Exception {
        return http.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).build(),
                HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void managementPort_isNotThePublicPort() {
        assertThat(managementPort).isNotEqualTo(serverPort);
    }

    @Test
    void health_isPublicOnManagementPort() throws Exception {
        HttpResponse<String> response = get(managementPort, "/actuator/health");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).contains("\"status\":\"UP\"");
    }

    @Test
    void livenessAndReadinessProbes_areAvailableOnManagementPort() throws Exception {
        assertThat(get(managementPort, "/actuator/health/liveness").statusCode()).isEqualTo(200);
        assertThat(get(managementPort, "/actuator/health/readiness").statusCode()).isEqualTo(200);
    }

    @Test
    void prometheus_exposesTheExpectedMetricsOnManagementPort() throws Exception {
        // Some traffic on the public port, so the HTTP server histogram has data
        get(serverPort, "/internal/media-auth");

        HttpResponse<String> response = get(managementPort, "/actuator/prometheus");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body())
                .contains("http_server_requests_seconds_bucket")
                .contains("hikaricp_connections_active")
                .contains("jvm_memory_used_bytes")
                .contains("asaltamontes_websocket_sessions_active")
                .contains("asaltamontes_messages_sent_total")
                .contains("application=\"asaltamontes\"");
    }

    @Test
    void actuatorIsNotServedOnThePublicPort() throws Exception {
        // Never 200: the request falls through to the API security (401 without token) or 404
        assertThat(get(serverPort, "/actuator/prometheus").statusCode()).isIn(401, 403, 404);
        assertThat(get(serverPort, "/actuator/health").statusCode()).isIn(401, 403, 404);
    }

    @Test
    void sensitiveEndpoints_areNotServed() throws Exception {
        for (String path : new String[] {"/actuator/env", "/actuator/heapdump", "/actuator/beans", "/actuator/metrics"}) {
            assertThat(get(managementPort, path).statusCode()).as(path).isIn(401, 404);
        }
    }
}
