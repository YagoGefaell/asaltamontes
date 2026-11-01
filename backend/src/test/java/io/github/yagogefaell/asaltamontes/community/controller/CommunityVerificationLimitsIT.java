package io.github.yagogefaell.asaltamontes.community.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;

import io.github.yagogefaell.asaltamontes.community.domain.Community;
import io.github.yagogefaell.asaltamontes.community.service.CommunityService;
import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import io.github.yagogefaell.asaltamontes.user.repository.UserAccountRepository;

/** T33a: the daily limit of requests for the seal and the verified-email rule when it is enforced. */
@TestPropertySource(properties = {
        "asaltamontes.rate-limit.enabled=true",
        "asaltamontes.rate-limit.verification-requests-per-day=2",
        "asaltamontes.verification.enforce=true"
})
class CommunityVerificationLimitsIT extends AbstractIntegrationTest {

    @Autowired private JdbcTemplate jdbc;
    @Autowired private CommunityService communityService;
    @Autowired private UserAccountRepository users;

    @Test
    void everyAttemptCounts_andGoingOverIs429WithRetryAfter() throws Exception {
        UserAccount owner = verifiedUser();
        Community community = communityService.create(
                new io.github.yagogefaell.asaltamontes.community.dto.CreateCommunityDto(testData.uniqueName("club"), "x", null, null), owner);
        String path = "/api/communities/" + community.getSlug() + "/verification-request";
        mockMvc.perform(post(path).with(auth.bearer(owner)).contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"club\"}"))
                .andExpect(status().isCreated());
        // Ends in a 409, and still counts
        mockMvc.perform(post(path).with(auth.bearer(owner)).contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"club\"}"))
                .andExpect(status().isConflict());
        mockMvc.perform(post(path).with(auth.bearer(owner)).contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"club\"}"))
                .andExpect(status().isTooManyRequests()).andExpect(header().exists("Retry-After"));
    }

    @Test
    void withoutAVerifiedEmail_itIsBlockedWhenEnforced() throws Exception {
        UserAccount owner = verifiedUser();
        Community community = communityService.create(
                new io.github.yagogefaell.asaltamontes.community.dto.CreateCommunityDto(testData.uniqueName("club"), "x", null, null), owner);
        jdbc.update("UPDATE users SET is_verified = false WHERE id = ?", owner.getId());

        mockMvc.perform(post("/api/communities/" + community.getSlug() + "/verification-request").with(auth.bearer(owner))
                .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"club\"}"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("EMAIL_NOT_VERIFIED"));
    }

    private UserAccount verifiedUser() {
        UserAccount user = testData.createUser();
        jdbc.update("UPDATE users SET is_verified = true WHERE id = ?", user.getId());
        return users.findById(user.getId()).orElseThrow();
    }
}
