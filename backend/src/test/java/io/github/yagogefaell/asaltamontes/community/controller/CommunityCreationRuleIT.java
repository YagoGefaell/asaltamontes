package io.github.yagogefaell.asaltamontes.community.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.ResultActions;

import io.github.yagogefaell.asaltamontes.community.dto.CreateCommunityDto;
import io.github.yagogefaell.asaltamontes.community.service.CommunityCreationRule;
import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.support.TestDataFactory;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;

/**
 * T83a (D-064.1): creating a community needs 4 weeks of account and 2 events she confirmed she went to (T79); she is told
 * what is missing. The administration and the verified accounts are exempt.
 */
class CommunityCreationRuleIT extends AbstractIntegrationTest {

    @Autowired private CommunityCreationRule rule;
    @Autowired private JdbcTemplate jdbc;

    @BeforeEach
    void ruleOn() {
        ReflectionTestUtils.setField(rule, "minAccountDays", 28);
        ReflectionTestUtils.setField(rule, "minAttended", 2);
    }

    @AfterEach
    void ruleOff() {
        ReflectionTestUtils.setField(rule, "minAccountDays", 0);
        ReflectionTestUtils.setField(rule, "minAttended", 0);
    }

    @Test
    void aNewAccount_cannotCreate_andIsToldWhenAndWhatIsMissing() throws Exception {
        UserAccount ana = testData.createUser();
        accountAge(ana, 19);

        mockMvc.perform(get("/api/communities/me/creation-rule").with(auth.bearer(ana)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.allowed").value(false))
                .andExpect(jsonPath("$.daysLeft").value(9))
                .andExpect(jsonPath("$.attendedMissing").value(2))
                .andExpect(jsonPath("$.reason").value(
                        "Podrás crear una comunidad dentro de 9 días y cuando confirmes que has ido a 2 quedadas más"));
        create(ana).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.detail").value(
                        "Podrás crear una comunidad dentro de 9 días y cuando confirmes que has ido a 2 quedadas más"));
        assertNoCommunityOwnedBy(ana);
    }

    @Test
    void anOldEnoughAccount_stillNeedsTheConfirmedAttendances() throws Exception {
        UserAccount org = testData.createUser();
        UserAccount ana = testData.createUser();
        accountAge(ana, 40);
        went(ana, org, true);
        went(ana, org, null); // she went to another but did not confirm it: does not count

        mockMvc.perform(get("/api/communities/me/creation-rule").with(auth.bearer(ana)))
                .andExpect(jsonPath("$.allowed").value(false))
                .andExpect(jsonPath("$.daysLeft").value(0))
                .andExpect(jsonPath("$.attendedMissing").value(1));
        create(ana).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.detail").value("Podrás crear una comunidad cuando confirmes que has ido a 1 quedada más"));

        went(ana, org, true);
        mockMvc.perform(get("/api/communities/me/creation-rule").with(auth.bearer(ana)))
                .andExpect(jsonPath("$.allowed").value(true))
                .andExpect(jsonPath("$.reason").doesNotExist());
        create(ana).andExpect(status().isCreated());
    }

    @Test
    void withoutTheAttendanceRequirement_onlyTheAccountAgeCounts() throws Exception {
        ReflectionTestUtils.setField(rule, "minAttended", 0);
        UserAccount ana = testData.createUser();
        accountAge(ana, 27);

        create(ana).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.detail").value("Podrás crear una comunidad dentro de 1 día"));

        accountAge(ana, 28);
        create(ana).andExpect(status().isCreated());
    }

    @Test
    void theAdministrationAndVerifiedAccounts_areExempt() throws Exception {
        UserAccount admin = testData.createUser();
        jdbc.update("UPDATE users SET role = 'ADMIN' WHERE id = ?", admin.getId());
        UserAccount official = testData.createUser();
        jdbc.update("UPDATE users SET verified_at = now() WHERE id = ?", official.getId());

        mockMvc.perform(get("/api/communities/me/creation-rule").with(auth.bearer(official)))
                .andExpect(jsonPath("$.allowed").value(true));
        create(admin).andExpect(status().isCreated());
        create(official).andExpect(status().isCreated());
    }

    @Test
    void theRule_needsASession() throws Exception {
        mockMvc.perform(get("/api/communities/me/creation-rule")).andExpect(status().isUnauthorized());
    }

    private void accountAge(UserAccount user, int days) {
        jdbc.update("UPDATE users SET created_at = ? WHERE id = ?", LocalDateTime.now().minusDays(days).minusMinutes(1),
                user.getId());
    }

    private void assertNoCommunityOwnedBy(UserAccount user) {
        Integer owned = jdbc.queryForObject("SELECT count(*) FROM communities WHERE created_by_id = ?", Integer.class, user.getId());
        org.assertj.core.api.Assertions.assertThat(owned).isZero();
    }

    /** She was going to a past event of {@code org}; {@code attended} true when she confirmed it, null without answering. */
    private void went(UserAccount user, UserAccount org, Boolean attended) throws Exception {
        String response = mockMvc.perform(post("/api/events").with(auth.bearer(org)).contentType(MediaType.APPLICATION_JSON)
                        .content(json(TestDataFactory.publishable(Map.of("title", testData.uniqueName("Salida"), "type", "MEETUP",
                                "timezone", "Europe/Madrid",
                                "startsAt", Instant.now().plus(3, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS).toString())))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        UUID id = UUID.fromString(objectMapper.readTree(response).get("id").asText());
        mockMvc.perform(post("/api/events/" + id + "/join").with(auth.bearer(user))).andExpect(status().isOk());
        jdbc.update("""
                UPDATE events SET starts_at = now() - interval '2 days', celebrated_at = now() - interval '1 day'
                WHERE public_id = ?""", id);
        if (attended != null) {
            jdbc.update("""
                    UPDATE event_attendees SET attended = ?, attended_source = 'SELF', attended_at = now()
                    WHERE user_id = ? AND event_id = (SELECT id FROM events WHERE public_id = ?)""", attended, user.getId(), id);
        }
    }

    private ResultActions create(UserAccount owner) throws Exception {
        return mockMvc.perform(post("/api/communities").with(auth.bearer(owner)).contentType(MediaType.APPLICATION_JSON)
                .content(json(new CreateCommunityDto(testData.uniqueName("Trail"), "Salidas los domingos", null, null,
                        testData.place()))));
    }
}
