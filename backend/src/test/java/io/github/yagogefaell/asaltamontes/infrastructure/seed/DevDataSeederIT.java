package io.github.yagogefaell.asaltamontes.infrastructure.seed;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;

import io.github.yagogefaell.asaltamontes.admin.staff.StaffAccountService;
import io.github.yagogefaell.asaltamontes.admin.staff.StaffAdminProperties;
import io.github.yagogefaell.asaltamontes.community.service.CommunityService;
import io.github.yagogefaell.asaltamontes.message.service.MessageService;
import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import io.github.yagogefaell.asaltamontes.user.repository.UserAccountRepository;
import io.github.yagogefaell.asaltamontes.user.service.FollowService;
import io.github.yagogefaell.asaltamontes.user.service.UserService;

/**
 * T02b: the seed creates a usable demo once, and running it again changes nothing.
 * The test database is shared (it already has users), so the seeder runs with force=true.
 */
class DevDataSeederIT extends AbstractIntegrationTest {

    @Autowired private UserAccountRepository userAccountRepository;
    @Autowired private UserService userService;
    @Autowired private io.github.yagogefaell.asaltamontes.user.repository.UserProfileRepository userProfileRepository;
    @Autowired private FollowService followService;
    @Autowired private CommunityService communityService;
    @Autowired private MessageService messageService;
    @Autowired private io.github.yagogefaell.asaltamontes.legal.LegalService legalService;
    @Autowired private io.github.yagogefaell.asaltamontes.legal.LegalProperties legalProperties;
    @Autowired private StaffAccountService staffAccountService;
    @Autowired private StaffAdminProperties staffAdminProperties;
    @Autowired private ApplicationContext applicationContext;

    @Test
    void seedsADemoYouCanLogInto_andIsIdempotent() throws Exception {
        DevDataSeeder seeder = new DevDataSeeder(userAccountRepository, userService, userProfileRepository, followService, communityService, messageService, legalService, staffAccountService, staffAdminProperties);
        ReflectionTestUtils.setField(seeder, "force", true);

        // Production default: the seed profile must start with the terms required (T25c)
        legalProperties.setRequireAcceptance(true);
        try {
            seeder.run();
        } finally {
            legalProperties.setRequireAcceptance(false);
        }
        long usersAfterFirstRun = userAccountRepository.count();
        seeder.run();

        assertThat(userAccountRepository.count()).isEqualTo(usersAfterFirstRun);

        String login = mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"demo\",\"password\":\"" + DevDataSeeder.PASSWORD + "\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String token = objectMapper.readTree(login).get("accessToken").asText();

        mockMvc.perform(get("/api/communities/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[?(@.name == 'Trail Vigo')].role").value(org.hamcrest.Matchers.hasItem("OWNER")));
        mockMvc.perform(get("/api/communities/trail-vigo").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
        String chats = mockMvc.perform(get("/api/conversations").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        // 8 private chats + the group (a plain list, or a page with "items" since T10b)
        var chatList = objectMapper.readTree(chats);
        assertThat((chatList.isArray() ? chatList : chatList.get("items")).size()).isGreaterThanOrEqualTo(9);

        // T121: a STAFF login to look at the admin panel
        UserAccount staff = userAccountRepository.findByUsernameIgnoreCase(DevDataSeeder.STAFF_USERNAME).orElseThrow();
        assertThat(staff.isStaff()).isTrue();
        String staffLogin = mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + DevDataSeeder.STAFF_USERNAME + "\",\"password\":\"" + DevDataSeeder.STAFF_PASSWORD + "\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        mockMvc.perform(get("/api/admin/metrics")
                        .header("Authorization", "Bearer " + objectMapper.readTree(staffLogin).get("accessToken").asText()))
                .andExpect(status().isOk());
    }

    @Test
    void withoutTheSeedProfile_nothingIsSeeded_soProductionGetsNoDemoStaff() {
        // The test context runs with the default profiles, like production: the seeder is not even a bean
        assertThat(applicationContext.getBeansOfType(DevDataSeeder.class)).isEmpty();
    }

    @Test
    void whenTheServerConfiguresItsOwnStaffAccount_theSeedDoesNotAddASecondOne() {
        StaffAdminProperties configured = new StaffAdminProperties();
        configured.setAdminUsername("someone_else");
        configured.setAdminPassword("a-long-enough-password");
        StaffAccountService mustNotBeCalled = org.mockito.Mockito.mock(StaffAccountService.class);
        DevDataSeeder seeder = new DevDataSeeder(userAccountRepository, userService, userProfileRepository, followService,
                communityService, messageService, legalService, mustNotBeCalled, configured);
        ReflectionTestUtils.setField(seeder, "force", true);

        seeder.run();

        org.mockito.Mockito.verifyNoInteractions(mustNotBeCalled);
    }
}
