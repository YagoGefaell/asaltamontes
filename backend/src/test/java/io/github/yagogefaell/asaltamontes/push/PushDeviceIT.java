package io.github.yagogefaell.asaltamontes.push;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;

import com.fasterxml.jackson.databind.JsonNode;

import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;

/** T42a: the push devices of a user (register, list, remove, limit, reassignment, purge). */
class PushDeviceIT extends AbstractIntegrationTest {

    private static final String KEY = "BNcRdreALRFXTkOOUHK1EtK2wtaz5Ry4YfYCA_0QTpQtUbVlUls0VJXg7A8u-Ts1XbjhazAkj7I99e8QcYP7DkM";
    private static final String AUTH = "tBHItJI5svbpez7KI4CCXg";

    @Autowired private JdbcTemplate jdbc;

    private static String webEndpoint() {
        return "https://fcm.googleapis.com/fcm/send/" + UUID.randomUUID();
    }

    private static String expoToken() {
        return "ExponentPushToken[" + UUID.randomUUID().toString().replace("-", "") + "]";
    }

    private static Map<String, Object> web(String endpoint) {
        Map<String, Object> body = new HashMap<>();
        body.put("channel", "WEB_PUSH");
        body.put("token", endpoint);
        body.put("p256dh", KEY);
        body.put("auth", AUTH);
        body.put("platform", "WEB");
        body.put("label", "Chrome en Android");
        return body;
    }

    private static Map<String, Object> expo(String token) {
        Map<String, Object> body = new HashMap<>();
        body.put("channel", "EXPO");
        body.put("token", token);
        body.put("platform", "ANDROID");
        body.put("label", "Pixel 8");
        return body;
    }

    private ResultActions register(UserAccount user, Map<String, Object> body) throws Exception {
        return mockMvc.perform(post("/api/push/devices").with(auth.bearer(user))
                .contentType(MediaType.APPLICATION_JSON).content(json(body)));
    }

    private ResultActions unregister(UserAccount user, String channel, String token) throws Exception {
        return mockMvc.perform(post("/api/push/devices/unregister").with(auth.bearer(user))
                .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("channel", channel, "token", token))));
    }

    private JsonNode list(UserAccount user) throws Exception {
        String body = mockMvc.perform(get("/api/push/devices").with(auth.bearer(user)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body);
    }

    private int rows(String token) {
        return jdbc.queryForObject("SELECT count(*) FROM push_devices WHERE token = ?", Integer.class, token);
    }

    @Test
    void requiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/push/devices")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/push/devices").contentType(MediaType.APPLICATION_JSON).content(json(web(webEndpoint()))))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/push/devices/" + UUID.randomUUID())).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/push/devices/unregister").contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("channel", "EXPO", "token", expoToken())))).andExpect(status().isUnauthorized());
    }

    @Test
    void webConfig_needsAuthentication_andIsOffWithoutVapidKeys() throws Exception {
        mockMvc.perform(get("/api/push/web-config")).andExpect(status().isUnauthorized());
        // The test profile has no VAPID keys: the client is told push is off and gets no key
        mockMvc.perform(get("/api/push/web-config").with(auth.bearer(testData.createUser())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(false))
                .andExpect(jsonPath("$.publicKey").doesNotExist());
    }

    @Test
    void register_isIdempotent_perChannelAndToken_andNeverReturnsTokenOrKeys() throws Exception {
        UserAccount ana = testData.createUser();
        String endpoint = webEndpoint();

        String first = register(ana, web(endpoint)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.channel").value("WEB_PUSH"))
                .andExpect(jsonPath("$.platform").value("WEB"))
                .andExpect(jsonPath("$.label").value("Chrome en Android"))
                .andExpect(jsonPath("$.token").doesNotExist())
                .andExpect(jsonPath("$.p256dh").doesNotExist())
                .andExpect(jsonPath("$.auth").doesNotExist())
                .andExpect(jsonPath("$.id").doesNotExist())
                .andReturn().getResponse().getContentAsString();
        UUID publicId = UUID.fromString(objectMapper.readTree(first).get("publicId").asText());

        Map<String, Object> again = web(endpoint);
        again.put("label", "Chrome 130");
        register(ana, again).andExpect(status().isOk())
                .andExpect(jsonPath("$.publicId").value(publicId.toString()))
                .andExpect(jsonPath("$.label").value("Chrome 130"));

        assertThat(rows(endpoint)).isEqualTo(1);
        assertThat(list(ana)).hasSize(1);
        assertThat(list(ana).get(0).get("publicId").asText()).isEqualTo(publicId.toString());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM push_devices WHERE token = ? AND public_id = ?::uuid",
                Integer.class, endpoint, publicId.toString())).isEqualTo(1);
    }

    @Test
    void sameTokenOnAnotherChannel_isAnotherDevice() throws Exception {
        UserAccount ana = testData.createUser();
        String token = expoToken();
        register(ana, expo(token)).andExpect(status().isCreated());
        // Not a valid Web Push endpoint, but it proves uniqueness is per channel: same text, other row
        jdbc.update("INSERT INTO push_devices (public_id, user_id, channel, token, p256dh, auth, platform) VALUES (?, ?, 'WEB_PUSH', ?, 'k', 'a', 'WEB')",
                UUID.randomUUID(), ana.getId(), token);
        assertThat(rows(token)).isEqualTo(2);
    }

    @Test
    void expoDevice_ignoresKeysAndStoresNone() throws Exception {
        UserAccount ana = testData.createUser();
        String token = expoToken();
        Map<String, Object> body = expo(token);
        body.put("p256dh", KEY);
        body.put("auth", AUTH);
        register(ana, body).andExpect(status().isCreated());
        assertThat(jdbc.queryForObject("SELECT p256dh IS NULL AND auth IS NULL FROM push_devices WHERE token = ?", Boolean.class, token)).isTrue();
    }

    @Test
    void aTokenOfAnotherUser_isReassignedToTheCaller_withANewPublicId() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        String endpoint = webEndpoint();

        String anas = register(ana, web(endpoint)).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        UUID anaId = UUID.fromString(objectMapper.readTree(anas).get("publicId").asText());

        register(bea, web(endpoint)).andExpect(status().isCreated());

        assertThat(rows(endpoint)).isEqualTo(1);
        assertThat(list(ana)).isEmpty();
        assertThat(list(bea)).hasSize(1);
        assertThat(list(bea).get(0).get("publicId").asText()).isNotEqualTo(anaId.toString());
        // The id Ana had is dead: it cannot remove Bea's device
        mockMvc.perform(delete("/api/push/devices/" + anaId).with(auth.bearer(ana))).andExpect(status().isNoContent());
        assertThat(list(bea)).hasSize(1);
    }

    @Test
    void remove_byPublicId_isIdempotent_andOnlyOfTheOwner() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        String endpoint = webEndpoint();
        String body = register(ana, web(endpoint)).andReturn().getResponse().getContentAsString();
        String publicId = objectMapper.readTree(body).get("publicId").asText();

        mockMvc.perform(delete("/api/push/devices/" + publicId).with(auth.bearer(bea))).andExpect(status().isNoContent());
        assertThat(rows(endpoint)).isEqualTo(1);

        mockMvc.perform(delete("/api/push/devices/" + publicId).with(auth.bearer(ana))).andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/push/devices/" + publicId).with(auth.bearer(ana))).andExpect(status().isNoContent());
        assertThat(rows(endpoint)).isZero();
        mockMvc.perform(delete("/api/push/devices/not-a-uuid").with(auth.bearer(ana))).andExpect(status().isBadRequest());
    }

    @Test
    void remove_byToken_isIdempotent_andOnlyOfTheOwner() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        String token = expoToken();
        register(ana, expo(token)).andExpect(status().isCreated());

        unregister(bea, "EXPO", token).andExpect(status().isNoContent());
        assertThat(rows(token)).isEqualTo(1);

        unregister(ana, "EXPO", token).andExpect(status().isNoContent());
        unregister(ana, "EXPO", token).andExpect(status().isNoContent());
        assertThat(rows(token)).isZero();
    }

    @Test
    void list_isOnlyTheCallersOwn_mostRecentlyUsedFirst() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        String older = expoToken();
        String newer = webEndpoint();
        register(ana, expo(older)).andExpect(status().isCreated());
        register(ana, web(newer)).andExpect(status().isCreated());
        register(bea, expo(expoToken())).andExpect(status().isCreated());

        JsonNode devices = list(ana);
        assertThat(devices).hasSize(2);
        assertThat(devices.get(0).get("channel").asText()).isEqualTo("WEB_PUSH");
        assertThat(devices.get(1).get("channel").asText()).isEqualTo("EXPO");
        assertThat(list(bea)).hasSize(1);
    }

    @Test
    void limitPerUser_theLeastRecentlyUsedLeaves() throws Exception {
        UserAccount ana = testData.createUser();
        List<String> tokens = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            String t = expoToken();
            tokens.add(t);
            register(ana, expo(t)).andExpect(status().isCreated());
        }
        // Refreshing the oldest makes it the most recently used one: the second oldest is the one that goes
        register(ana, expo(tokens.get(0))).andExpect(status().isOk());
        String eleventh = expoToken();
        register(ana, expo(eleventh)).andExpect(status().isCreated());

        assertThat(list(ana)).hasSize(10);
        assertThat(rows(eleventh)).isEqualTo(1);
        assertThat(rows(tokens.get(0))).isEqualTo(1);
        assertThat(rows(tokens.get(1))).isZero();
        assertThat(rows(tokens.get(2))).isEqualTo(1);
    }

    @Test
    void validation_rejectsMalformedRequests() throws Exception {
        UserAccount ana = testData.createUser();

        register(ana, Map.of("token", expoToken(), "platform", "ANDROID")).andExpect(status().isBadRequest()); // no channel
        register(ana, Map.of("channel", "SMOKE_SIGNAL", "token", "x", "platform", "WEB")).andExpect(status().isBadRequest());
        register(ana, Map.of("channel", "EXPO", "token", "  ", "platform", "ANDROID")).andExpect(status().isBadRequest());
        register(ana, expoWith("token", "not-an-expo-token")).andExpect(status().isBadRequest());
        register(ana, expoWith("platform", "WEB")).andExpect(status().isBadRequest());
        register(ana, expoWith("label", "x".repeat(81))).andExpect(status().isBadRequest());
        register(ana, expoWith("label", "bad\nlabel")).andExpect(status().isBadRequest());

        Map<String, Object> noKeys = web(webEndpoint());
        noKeys.remove("p256dh");
        register(ana, noKeys).andExpect(status().isBadRequest());
        Map<String, Object> badKeys = web(webEndpoint());
        badKeys.put("auth", "no spaces <script>");
        register(ana, badKeys).andExpect(status().isBadRequest());
        Map<String, Object> notWebPlatform = web(webEndpoint());
        notWebPlatform.put("platform", "IOS");
        register(ana, notWebPlatform).andExpect(status().isBadRequest());

        assertThat(list(ana)).isEmpty();
    }

    @Test
    void webPushEndpoint_mustBeAPublicHttpsUrl() throws Exception {
        UserAccount ana = testData.createUser();
        for (String bad : List.of(
                "http://fcm.googleapis.com/fcm/send/abc",
                "https://127.0.0.1/push/abc",
                "https://10.0.0.5/push/abc",
                "https://[::1]/push/abc",
                "https://localhost/push/abc",
                "https://printer.local/push/abc",
                "https://intranet/push/abc",
                "https://fcm.googleapis.com:8443/fcm/send/abc",
                "https://user:pass@fcm.googleapis.com/fcm/send/abc",
                "ftp://fcm.googleapis.com/fcm/send/abc",
                "https://localhost./push/abc",
                "https://metadata.google.internal./push/abc",
                "https://evil.example.com/push/abc",
                "https://fcm.googleapis.com.evil.example.com/push/abc",
                "not a url")) {
            register(ana, web(bad)).andExpect(status().isBadRequest());
        }
        assertThat(list(ana)).isEmpty();
        register(ana, web("https://updates.push.services.mozilla.com/wpush/v2/" + UUID.randomUUID())).andExpect(status().isCreated());
    }

    @Test
    void purgingTheAccount_removesAllItsDevices_andOnlyThose() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        register(ana, expo(expoToken())).andExpect(status().isCreated());
        register(ana, web(webEndpoint())).andExpect(status().isCreated());
        register(bea, expo(expoToken())).andExpect(status().isCreated());

        // Delete the account (grace period already over) and run the purge
        jdbc.update("UPDATE users SET deletion_requested_at = now() - interval '15 days' WHERE id = ?", ana.getId());
        // BUG-153: the purge skips a row another transaction holds (SKIP LOCKED), e.g. the last-active day written in the
        // background after her own requests; the job tries again later, the test waits for it
        org.awaitility.Awaitility.await().atMost(java.time.Duration.ofSeconds(10)).until(() -> purge(ana));

        assertThat(jdbc.queryForObject("SELECT count(*) FROM push_devices WHERE user_id = ?", Integer.class, ana.getId())).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM push_devices WHERE user_id = ?", Integer.class, bea.getId())).isEqualTo(1);
    }

    @Autowired private io.github.yagogefaell.asaltamontes.user.deletion.AccountPurgeService purgeService;

    private boolean purge(UserAccount user) {
        return purgeService.purge(user.getId());
    }

    private static Map<String, Object> expoWith(String field, Object value) {
        Map<String, Object> body = expo(expoToken());
        body.put(field, value);
        return body;
    }
}
