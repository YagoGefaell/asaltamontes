package io.github.yagogefaell.asaltamontes.recommendation;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;

/** T32: the recommendations have their own per-user limit. */
@TestPropertySource(properties = {
        "asaltamontes.rate-limit.enabled=true",
        "asaltamontes.rate-limit.recommendations-per-minute=3"})
class RecommendationRateLimitIT extends AbstractIntegrationTest {

    @Test
    void overTheLimit_is429WithRetryAfter_perUser() throws Exception {
        UserAccount me = testData.createUser();
        for (int i = 0; i < 3; i++) {
            mockMvc.perform(get("/api/recommendations/communities").with(auth.bearer(me))).andExpect(status().isOk());
        }
        mockMvc.perform(get("/api/recommendations/communities").with(auth.bearer(me)))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"));
        mockMvc.perform(get("/api/recommendations/communities").with(auth.bearer(testData.createUser())))
                .andExpect(status().isOk());
    }

    @Test
    void users_shareTheLimitWithCommunities() throws Exception {
        UserAccount me = testData.createUser();
        mockMvc.perform(get("/api/recommendations/users").with(auth.bearer(me))).andExpect(status().isOk());
        mockMvc.perform(get("/api/recommendations/communities").with(auth.bearer(me))).andExpect(status().isOk());
        mockMvc.perform(get("/api/recommendations/users").with(auth.bearer(me))).andExpect(status().isOk());
        mockMvc.perform(get("/api/recommendations/users").with(auth.bearer(me)))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"));
    }
}
