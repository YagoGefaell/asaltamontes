package io.github.yagogefaell.asaltamontes.push;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;

import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;

/** T42a: registering devices has its own per-user limit. */
@TestPropertySource(properties = {
        "asaltamontes.rate-limit.enabled=true",
        "asaltamontes.rate-limit.push-devices-per-minute=2"})
class PushDeviceRateLimitIT extends AbstractIntegrationTest {

    private void register(UserAccount user, org.springframework.test.web.servlet.ResultMatcher expected) throws Exception {
        mockMvc.perform(post("/api/push/devices").with(auth.bearer(user)).contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("channel", "EXPO", "token", "ExponentPushToken[" + UUID.randomUUID().toString().replace("-", "") + "]",
                        "platform", "IOS"))))
                .andExpect(expected);
    }

    @Test
    void overTheLimit_is429WithRetryAfter_perUser() throws Exception {
        UserAccount me = testData.createUser();
        register(me, status().isCreated());
        register(me, status().isCreated());
        mockMvc.perform(post("/api/push/devices").with(auth.bearer(me)).contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("channel", "EXPO", "token", "ExponentPushToken[abcdefghij]", "platform", "IOS"))))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"));
        register(testData.createUser(), status().isCreated());
    }
}
