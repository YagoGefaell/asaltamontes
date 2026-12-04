package io.github.yagogefaell.asaltamontes.community.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;

import io.github.yagogefaell.asaltamontes.community.domain.Community;
import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;

/** T75 (D-077): the administration renames a community keeping its seal, audited; a rename by the owner still removes it. */
class AdminRenameCommunityIT extends AbstractIntegrationTest {

    @Autowired private JdbcTemplate jdbc;

    @Test
    void aRenameByTheAdministration_keepsTheSeal_andIsAudited_aRenameByTheOwner_doesNot() throws Exception {
        UserAccount owner = testData.createUser();
        Community community = testData.createCommunity(owner);
        jdbc.update("UPDATE communities SET verified_at = now() WHERE id = ?", community.getId());
        UserAccount admin = testData.createUser();
        jdbc.update("UPDATE users SET role = 'ADMIN' WHERE id = ?", admin.getId());
        String newName = testData.uniqueName("Asaltamontes Vigo");

        rename(owner, community, newName).andExpect(status().isForbidden());
        rename(admin, community, "  ").andExpect(status().isBadRequest());
        rename(admin, community, newName).andExpect(status().isNoContent());

        assertThat(jdbc.queryForObject("SELECT name FROM communities WHERE id = ?", String.class, community.getId())).isEqualTo(newName);
        assertThat(jdbc.queryForObject("SELECT verified_at IS NOT NULL FROM communities WHERE id = ?", Boolean.class, community.getId())).isTrue();
        assertThat(jdbc.queryForObject("SELECT note FROM admin_audit_log WHERE action = 'COMMUNITY_RENAMED' AND actor_id = ?",
                String.class, admin.getId())).isEqualTo(community.getName() + " → " + newName);

        Community taken = testData.createCommunity(testData.createUser());
        rename(admin, community, taken.getName()).andExpect(status().isConflict());

        mockMvc.perform(patch("/api/communities/" + community.getPublicId()).with(auth.bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("name", testData.uniqueName("Otro")))))
                .andExpect(status().isOk());
        assertThat(jdbc.queryForObject("SELECT verified_at IS NULL FROM communities WHERE id = ?", Boolean.class, community.getId())).isTrue();
    }

    private ResultActions rename(UserAccount user, Community community, String name) throws Exception {
        return mockMvc.perform(patch("/api/admin/communities/" + community.getSlug() + "/name").with(auth.bearer(user))
                .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("name", name))));
    }
}
