package io.github.yagogefaell.asaltamontes.admin.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.fasterxml.jackson.databind.JsonNode;

import io.github.yagogefaell.asaltamontes.community.domain.Community;
import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;

/**
 * T76 (D-061 read with D-077): the administration designates, removes and makes owner the coordinators of a verified
 * community from the panel. Only ADMIN, every action audited, the seal stays on a transfer from the panel.
 */
class AdminCoordinatorIT extends AbstractIntegrationTest {

    @Autowired private JdbcTemplate jdbc;

    private UserAccount withRole(String role) {
        UserAccount user = testData.createUser();
        jdbc.update("UPDATE users SET role = ? WHERE id = ?", role, user.getId());
        return user;
    }

    private Community verified(UserAccount owner) {
        Community community = testData.createCommunity(owner);
        jdbc.update("UPDATE communities SET verified_at = now() WHERE id = ?", community.getId());
        return community;
    }

    private void join(UserAccount user, Community community) throws Exception {
        mockMvc.perform(post("/api/communities/" + community.getPublicId() + "/join").with(auth.bearer(user)))
                .andExpect(status().is2xxSuccessful());
    }

    private String role(Community community, UserAccount user) {
        return jdbc.queryForObject("SELECT role FROM community_members WHERE community_id = ? AND user_account_id = ?",
                String.class, community.getId(), user.getId());
    }

    private boolean designated(Community community, UserAccount user) {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT designated_at IS NOT NULL FROM community_members WHERE community_id = ? AND user_account_id = ?",
                Boolean.class, community.getId(), user.getId()));
    }

    private boolean isVerified(Community community) {
        return Boolean.TRUE.equals(jdbc.queryForObject("SELECT verified_at IS NOT NULL FROM communities WHERE id = ?",
                Boolean.class, community.getId()));
    }

    private long audits(String action, UserAccount actor, Community community, UserAccount target) {
        return jdbc.queryForObject("""
                SELECT COUNT(*) FROM admin_audit_log
                WHERE action = ? AND actor_id = ? AND target_type = 'COMMUNITY' AND target_public_id = ? AND target_user_id = ?
                """, Long.class, action, actor.getId(), community.getPublicId(), target.getId());
    }

    private ResultActions designate(UserAccount actor, Community community, String username) throws Exception {
        return mockMvc.perform(post("/api/admin/communities/" + community.getSlug() + "/captains").with(auth.bearer(actor))
                .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("username", username))));
    }

    private ResultActions remove(UserAccount actor, Community community, String username) throws Exception {
        return mockMvc.perform(delete("/api/admin/communities/" + community.getSlug() + "/captains/" + username).with(auth.bearer(actor)));
    }

    private ResultActions transfer(UserAccount actor, Community community, String username) throws Exception {
        return mockMvc.perform(put("/api/admin/communities/" + community.getSlug() + "/owner").with(auth.bearer(actor))
                .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("username", username))));
    }

    private JsonNode body(ResultActions result) throws Exception {
        return objectMapper.readTree(result.andReturn().getResponse().getContentAsString());
    }

    @Test
    void onlyAnAdmin_usesTheEndpoints_neitherStaffNorAPlainUserNorTheOwner() throws Exception {
        UserAccount owner = testData.createUser();
        Community community = verified(owner);
        UserAccount member = testData.createUser();
        join(member, community);
        String base = "/api/admin/communities/" + community.getSlug();
        String body = json(Map.of("username", member.getUsername()));

        List<MockHttpServletRequestBuilder> requests = new ArrayList<>(List.of(
                get(base + "/captains"),
                get(base + "/role-log"),
                get("/api/admin/communities/owner-rule-warnings"),
                post(base + "/captains").contentType(MediaType.APPLICATION_JSON).content(body),
                delete(base + "/captains/" + owner.getUsername()),
                put(base + "/owner").contentType(MediaType.APPLICATION_JSON).content(body)));
        for (MockHttpServletRequestBuilder request : requests) {
            mockMvc.perform(request).andExpect(status().isUnauthorized());
        }
        for (UserAccount user : List.of(testData.createUser(), withRole("MODERATOR"), owner)) {
            for (MockHttpServletRequestBuilder request : List.of(
                    get(base + "/captains"), get(base + "/role-log"), get("/api/admin/communities/owner-rule-warnings"),
                    post(base + "/captains").contentType(MediaType.APPLICATION_JSON).content(body),
                    delete(base + "/captains/" + owner.getUsername()),
                    put(base + "/owner").contentType(MediaType.APPLICATION_JSON).content(body))) {
                mockMvc.perform(request.with(auth.bearer(user))).andExpect(status().isForbidden());
            }
        }
        assertThat(role(community, member)).isEqualTo("MEMBER");
        assertThat(role(community, owner)).isEqualTo("OWNER");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM admin_audit_log WHERE target_public_id = ?", Long.class,
                community.getPublicId())).isZero();
    }

    @Test
    void anAdmin_designatesAMember_andAnOwner_andRemovesACaptain_eachOneAudited() throws Exception {
        UserAccount admin = withRole("ADMIN");
        UserAccount owner = testData.createUser();
        Community community = verified(owner);
        UserAccount member = testData.createUser();
        join(member, community);

        // A member becomes a designated moderator
        designate(admin, community, member.getUsername().toUpperCase()).andExpect(status().isNoContent());
        assertThat(role(community, member)).isEqualTo("MODERATOR");
        assertThat(designated(community, member)).isTrue();
        assertThat(audits("COORDINATOR_DESIGNATED", admin, community, member)).isEqualTo(1);
        designate(admin, community, member.getUsername()).andExpect(status().isConflict());
        assertThat(audits("COORDINATOR_DESIGNATED", admin, community, member)).isEqualTo(1);

        // The owner keeps her role and is designated: the rule is met
        mockMvc.perform(get("/api/admin/communities/" + community.getSlug() + "/captains").with(auth.bearer(admin)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.ownerRuleMet").value(false))
                .andExpect(jsonPath("$.verified").value(true));
        designate(admin, community, owner.getUsername()).andExpect(status().isNoContent());
        assertThat(role(community, owner)).isEqualTo("OWNER");
        JsonNode captains = body(mockMvc.perform(get("/api/admin/communities/" + community.getSlug() + "/captains")
                .with(auth.bearer(admin))).andExpect(status().isOk()));
        assertThat(captains.get("ownerRuleMet").asBoolean()).isTrue();
        assertThat(captains.get("captains")).hasSize(2);
        assertThat(captains.get("captains").get(0).get("username").asText()).isEqualTo(owner.getUsername());
        assertThat(captains.get("captains").get(0).get("designated").asBoolean()).isTrue();
        assertThat(captains.get("captains").get(1).get("role").asText()).isEqualTo("MODERATOR");

        // Removing: the owner only by a transfer; a moderator goes back to member and loses the designation
        remove(admin, community, owner.getUsername()).andExpect(status().isConflict());
        remove(admin, community, member.getUsername()).andExpect(status().isNoContent());
        assertThat(role(community, member)).isEqualTo("MEMBER");
        assertThat(designated(community, member)).isFalse();
        assertThat(audits("COORDINATOR_REMOVED", admin, community, member)).isEqualTo(1);
        remove(admin, community, member.getUsername()).andExpect(status().isConflict());

        // Someone who is not a member, or a community that does not exist
        designate(admin, community, testData.createUser().getUsername()).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/admin/communities/no-existe-xyz/captains").with(auth.bearer(admin))).andExpect(status().isNotFound());
        designate(admin, community, " ").andExpect(status().isBadRequest());
    }

    @Test
    void aModeratorNamedByTheOwner_isACaptainButNotDesignated_andHerPromotionIsInTheRoleLog() throws Exception {
        UserAccount admin = withRole("ADMIN");
        UserAccount owner = testData.createUser();
        Community community = verified(owner);
        UserAccount member = testData.createUser();
        join(member, community);
        mockMvc.perform(put("/api/communities/" + community.getPublicId() + "/members/" + member.getUsername() + "/role")
                .with(auth.bearer(owner)).contentType(MediaType.APPLICATION_JSON).content(json(Map.of("role", "MODERATOR"))))
                .andExpect(status().is2xxSuccessful());

        JsonNode captains = body(mockMvc.perform(get("/api/admin/communities/" + community.getSlug() + "/captains")
                .with(auth.bearer(admin))).andExpect(status().isOk()));
        assertThat(captains.get("captains").get(1).get("username").asText()).isEqualTo(member.getUsername());
        assertThat(captains.get("captains").get(1).get("designated").asBoolean()).isFalse();

        JsonNode log = body(mockMvc.perform(get("/api/admin/communities/" + community.getSlug() + "/role-log")
                .with(auth.bearer(admin))).andExpect(status().isOk()));
        assertThat(log.get("items")).hasSize(1);
        assertThat(log.get("items").get(0).get("action").asText()).isEqualTo("PROMOTE");
        assertThat(log.get("items").get(0).get("actorUsername").asText()).isEqualTo(owner.getUsername());
        assertThat(log.get("items").get(0).get("targetUsername").asText()).isEqualTo(member.getUsername());

        // A designated moderator the owner demotes, and promotes again, is no longer designated
        designate(admin, community, member.getUsername()).andExpect(status().isNoContent());
        for (String role : List.of("MEMBER", "MODERATOR")) {
            mockMvc.perform(put("/api/communities/" + community.getPublicId() + "/members/" + member.getUsername() + "/role")
                    .with(auth.bearer(owner)).contentType(MediaType.APPLICATION_JSON).content(json(Map.of("role", role))))
                    .andExpect(status().is2xxSuccessful());
        }
        assertThat(designated(community, member)).isFalse();
        // Expelled: back to member, no designation left behind
        designate(admin, community, member.getUsername()).andExpect(status().isNoContent());
        mockMvc.perform(post("/api/communities/" + community.getPublicId() + "/members/" + member.getUsername() + "/ban")
                .with(auth.bearer(owner)).contentType(MediaType.APPLICATION_JSON).content(json(Map.of())))
                .andExpect(status().is2xxSuccessful());
        assertThat(role(community, member)).isEqualTo("MEMBER");
        assertThat(designated(community, member)).isFalse();
        designate(admin, community, member.getUsername()).andExpect(status().isConflict());
    }

    @Test
    void aTransferFromThePanel_keepsTheSeal_designatesTheNewOwner_andIsAudited_oneByTheOwnerStillRemovesIt() throws Exception {
        UserAccount admin = withRole("ADMIN");
        UserAccount owner = testData.createUser();
        Community community = verified(owner);
        UserAccount coordinator = testData.createUser();
        join(coordinator, community);

        transfer(admin, community, owner.getUsername()).andExpect(status().isConflict());
        transfer(admin, community, coordinator.getUsername()).andExpect(status().isNoContent());

        assertThat(isVerified(community)).isTrue();
        assertThat(role(community, coordinator)).isEqualTo("OWNER");
        assertThat(designated(community, coordinator)).isTrue();
        assertThat(role(community, owner)).isEqualTo("MODERATOR");
        assertThat(designated(community, owner)).isFalse();
        assertThat(audits("COMMUNITY_OWNER_CHANGED", admin, community, coordinator)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM admin_audit_log WHERE action = 'COMMUNITY_UNVERIFIED_AUTO' AND target_public_id = ?",
                Long.class, community.getPublicId())).isZero();
        mockMvc.perform(get("/api/admin/communities/" + community.getSlug() + "/captains").with(auth.bearer(admin)))
                .andExpect(jsonPath("$.ownerRuleMet").value(true));

        // A transfer by the owner herself still costs the seal (T33)
        mockMvc.perform(post("/api/communities/" + community.getPublicId() + "/transfer-ownership/" + owner.getUsername())
                .with(auth.bearer(coordinator))).andExpect(status().is2xxSuccessful());
        assertThat(isVerified(community)).isFalse();

        // Without the seal the panel does not designate nor transfer
        designate(admin, community, coordinator.getUsername()).andExpect(status().isConflict());
        transfer(admin, community, coordinator.getUsername()).andExpect(status().isConflict());
        assertThat(role(community, owner)).isEqualTo("OWNER");
    }

    @Test
    void theTransfer_refusesAnExpelledMember_aSuspendedAccount_andSomeoneOutside() throws Exception {
        UserAccount admin = withRole("ADMIN");
        UserAccount owner = testData.createUser();
        Community community = verified(owner);
        UserAccount expelled = testData.createUser();
        join(expelled, community);
        mockMvc.perform(post("/api/communities/" + community.getPublicId() + "/members/" + expelled.getUsername() + "/ban")
                .with(auth.bearer(owner)).contentType(MediaType.APPLICATION_JSON).content(json(Map.of())))
                .andExpect(status().is2xxSuccessful());
        UserAccount suspended = testData.createUser();
        join(suspended, community);
        jdbc.update("UPDATE users SET suspended_permanently = true WHERE id = ?", suspended.getId());

        transfer(admin, community, expelled.getUsername()).andExpect(status().isConflict());
        transfer(admin, community, suspended.getUsername()).andExpect(status().isConflict());
        designate(admin, community, suspended.getUsername()).andExpect(status().isConflict());
        transfer(admin, community, testData.createUser().getUsername()).andExpect(status().isNotFound());
        assertThat(role(community, owner)).isEqualTo("OWNER");
    }

    @Test
    void aDesignation_isForItsCommunity_aMergeDoesNotCarryItIntoTheKeptOne() throws Exception {
        UserAccount admin = withRole("ADMIN");
        Community keep = verified(testData.createUser());
        UserAccount fromOwner = testData.createUser();
        Community from = verified(fromOwner);
        UserAccount coordinator = testData.createUser();
        join(coordinator, from);
        designate(admin, from, coordinator.getUsername()).andExpect(status().isNoContent());
        designate(admin, from, fromOwner.getUsername()).andExpect(status().isNoContent());

        mockMvc.perform(post("/api/admin/communities/" + keep.getSlug() + "/merge").with(auth.bearer(admin))
                .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("fromSlug", from.getSlug()))))
                .andExpect(status().is2xxSuccessful());

        assertThat(role(keep, coordinator)).isEqualTo("MODERATOR");
        assertThat(designated(keep, coordinator)).isFalse();
        assertThat(role(keep, fromOwner)).isEqualTo("MODERATOR");
        assertThat(designated(keep, fromOwner)).isFalse();
    }

    @Test
    void thePanel_listsTheVerifiedCommunities_whoseOwnerIsNeitherTheAssociationNorDesignated() throws Exception {
        UserAccount admin = withRole("ADMIN");
        Community breaking = verified(testData.createUser());
        UserAccount designatedOwner = testData.createUser();
        Community designatedOne = verified(designatedOwner);
        designate(admin, designatedOne, designatedOwner.getUsername()).andExpect(status().isNoContent());
        Community notVerified = testData.createCommunity(testData.createUser());
        UserAccount association = jdbc.queryForObject("SELECT COUNT(*) FROM users WHERE LOWER(username) = 'asaltamontesfemale'",
                Long.class) == 0 ? testData.createUser("asaltamontesfemale") : null;
        Community associationOne = association == null ? null : verified(association);

        List<String> slugs = new ArrayList<>();
        String before = null;
        do {
            var request = get("/api/admin/communities/owner-rule-warnings").param("limit", "2").with(auth.bearer(admin));
            if (before != null) {
                request = request.param("before", before);
            }
            JsonNode page = body(mockMvc.perform(request).andExpect(status().isOk()));
            page.get("items").forEach(item -> slugs.add(item.get("slug").asText()));
            before = page.hasNonNull("nextBefore") ? page.get("nextBefore").asText() : null;
        } while (before != null);

        assertThat(slugs).contains(breaking.getSlug()).doesNotContain(designatedOne.getSlug(), notVerified.getSlug());
        assertThat(slugs).doesNotHaveDuplicates();
        if (associationOne != null) {
            // Without the ✓ of an account, the username alone does not make her the association (a lookalike)
            assertThat(slugs).contains(associationOne.getSlug());
            jdbc.update("UPDATE users SET verified_at = now() WHERE id = ?", association.getId());
            JsonNode all = body(mockMvc.perform(get("/api/admin/communities/owner-rule-warnings").param("limit", "50")
                    .with(auth.bearer(admin))).andExpect(status().isOk()));
            List<String> after = new ArrayList<>();
            all.get("items").forEach(item -> after.add(item.get("slug").asText()));
            if (all.get("nextBefore").isNull()) {
                assertThat(after).doesNotContain(associationOne.getSlug());
            }
            mockMvc.perform(get("/api/admin/communities/" + associationOne.getSlug() + "/captains").with(auth.bearer(admin)))
                    .andExpect(jsonPath("$.ownerRuleMet").value(true)).andExpect(jsonPath("$.captains[0].association").value(true));
        }
        mockMvc.perform(get("/api/admin/communities/owner-rule-warnings").param("before", "basura").with(auth.bearer(admin)))
                .andExpect(status().isBadRequest());
    }
}
