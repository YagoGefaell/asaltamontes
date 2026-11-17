package io.github.yagogefaell.asaltamontes.user.activity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.sql.Date;
import java.time.Duration;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;

import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.support.StompTestClient;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;

/** T46a: {@code users.last_active_on} is written when she connects, and at most once a day. */
class UserActivityRecorderIT extends AbstractIntegrationTest {

    @Autowired private JdbcTemplate jdbc;
    @Autowired private UserActivityRecorder recorder;
    @LocalServerPort private int port;

    private LocalDate lastActive(UserAccount user) {
        Date date = jdbc.queryForObject("SELECT last_active_on FROM users WHERE id = ?", Date.class, user.getId());
        return date == null ? null : date.toLocalDate();
    }

    @Test
    void connectingOverWebSocket_recordsToday_andReconnectingDoesNotWriteAgain() throws Exception {
        UserAccount user = testData.createUser();
        assertThat(lastActive(user)).isNull();
        String token = auth.loginAs(user);

        var first = new StompTestClient(port, objectMapper).connect("Bearer " + token);
        await().atMost(Duration.ofSeconds(5)).until(() -> LocalDate.now().equals(lastActive(user)));
        first.disconnect();

        // Marker: if a reconnection wrote again, the marker would be overwritten with today
        LocalDate marker = LocalDate.now().minusDays(1);
        jdbc.update("UPDATE users SET last_active_on = ? WHERE id = ?", Date.valueOf(marker), user.getId());
        for (int i = 0; i < 3; i++) {
            var again = new StompTestClient(port, objectMapper).connect("Bearer " + token);
            again.disconnect();
        }
        Thread.sleep(500); // time for the (non-)write
        assertThat(lastActive(user)).isEqualTo(marker);
    }

    @Test
    void fiftyReconnections_writeOnce() {
        UserAccount user = testData.createUser();
        for (int i = 0; i < 50; i++) {
            recorder.record(user.getId());
            if (i == 0) {
                assertThat(lastActive(user)).isEqualTo(LocalDate.now());
                jdbc.update("UPDATE users SET last_active_on = ? WHERE id = ?", Date.valueOf(LocalDate.now().minusDays(1)), user.getId());
            }
        }
        assertThat(lastActive(user)).isEqualTo(LocalDate.now().minusDays(1));
    }

    @Test
    void theUpdateItselfWritesOncePerDay_andNeverGoesBack() {
        UserAccount user = testData.createUser();
        LocalDate today = LocalDate.now();
        assertThat(recorder.markActive(user.getId(), today)).isEqualTo(1);
        assertThat(recorder.markActive(user.getId(), today)).isZero();
        assertThat(recorder.markActive(user.getId(), today.minusDays(3))).isZero();
        assertThat(recorder.markActive(user.getId(), today.plusDays(1))).isEqualTo(1);
    }
}
