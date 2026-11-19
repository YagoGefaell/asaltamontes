package io.github.yagogefaell.asaltamontes.push;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import io.github.yagogefaell.asaltamontes.push.service.PushMessage;
import io.github.yagogefaell.asaltamontes.push.service.PushSender.Outcome;
import io.github.yagogefaell.asaltamontes.push.service.PushSender.Result;
import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;

/** T49c: the test notice of a device (POST /api/push/devices/{id}/test). */
class PushTestNoticeIT extends AbstractIntegrationTest {

    private static final String KEY = "BNcRdreALRFXTkOOUHK1EtK2wtaz5Ry4YfYCA_0QTpQtUbVlUls0VJXg7A8u-Ts1XbjhazAkj7I99e8QcYP7DkM";
    private static final String AUTH = "tBHItJI5svbpez7KI4CCXg";

    @Autowired private JdbcTemplate jdbc;

    private record Device(UUID publicId, String endpoint) {
    }

    private Device device(UserAccount user) {
        String endpoint = "https://fcm.googleapis.com/fcm/send/" + UUID.randomUUID();
        UUID publicId = UUID.randomUUID();
        jdbc.update("INSERT INTO push_devices (public_id, user_id, channel, token, p256dh, auth, platform, label) "
                + "VALUES (?, ?, 'WEB_PUSH', ?, ?, ?, 'WEB', 'test')", publicId, user.getId(), endpoint, KEY, AUTH);
        return new Device(publicId, endpoint);
    }

    @Test
    void sendsAFixedNoticeToHerOwnDevice_andReturnsTheRealOutcome() throws Exception {
        UserAccount ana = testData.createUser();
        Device device = device(ana);
        pushes.answer(device.endpoint(), new Outcome(Result.DELIVERED, 201, "push.apple.com", null));

        mockMvc.perform(post("/api/push/devices/{id}/test", device.publicId()).with(auth.bearer(ana)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("DELIVERED"))
                .andExpect(jsonPath("$.status").value(201))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("ha aceptado")));

        assertThat(pushes.sentTo(device.endpoint())).hasSize(1);
        PushMessage sent = pushes.sentTo(device.endpoint()).get(0);
        assertThat(sent.title()).isEqualTo("Aviso de prueba");
        assertThat(sent.type()).isEqualTo("TEST");
    }

    @Test
    void itSkipsPresenceAndPreferences() throws Exception {
        UserAccount ana = testData.createUser();
        Device device = device(ana);
        jdbc.update("INSERT INTO push_preferences (user_id, chat_messages) VALUES (?, false) "
                + "ON CONFLICT (user_id) DO UPDATE SET chat_messages = false", ana.getId());

        mockMvc.perform(post("/api/push/devices/{id}/test", device.publicId()).with(auth.bearer(ana))).andExpect(status().isOk());

        assertThat(pushes.sentTo(device.endpoint())).hasSize(1);
    }

    @Test
    void aRejectionIsReportedWithItsStatusAndReason_andAGoneDeviceIsRemoved() throws Exception {
        UserAccount ana = testData.createUser();
        Device rejected = device(ana);
        Device gone = device(ana);
        pushes.answer(rejected.endpoint(), new Outcome(Result.FAILED, 403, "push.apple.com", "BadJwtToken"));
        pushes.answer(gone.endpoint(), new Outcome(Result.GONE, 410, "push.apple.com", null));

        mockMvc.perform(post("/api/push/devices/{id}/test", rejected.publicId()).with(auth.bearer(ana)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("FAILED"))
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.reason").value("BadJwtToken"))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("rechazado la identidad")));
        mockMvc.perform(post("/api/push/devices/{id}/test", gone.publicId()).with(auth.bearer(ana)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("GONE"));

        assertThat(jdbc.queryForObject("SELECT count(*) FROM push_devices WHERE token = ?", Integer.class, rejected.endpoint())).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM push_devices WHERE token = ?", Integer.class, gone.endpoint())).isZero();
    }

    @Test
    void someoneElsesOrUnknownDeviceIs404_andNothingIsSent() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        Device anas = device(ana);

        mockMvc.perform(post("/api/push/devices/{id}/test", anas.publicId()).with(auth.bearer(bea))).andExpect(status().isNotFound());
        mockMvc.perform(post("/api/push/devices/{id}/test", UUID.randomUUID()).with(auth.bearer(ana))).andExpect(status().isNotFound());
        mockMvc.perform(post("/api/push/devices/{id}/test", anas.publicId())).andExpect(status().isUnauthorized());

        assertThat(pushes.sentTo(anas.endpoint())).isEmpty();
    }
}
