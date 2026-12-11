package io.github.yagogefaell.asaltamontes.community.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;

import com.fasterxml.jackson.databind.JsonNode;

import io.github.yagogefaell.asaltamontes.community.domain.Community;
import io.github.yagogefaell.asaltamontes.community.service.CommunityModerationService;
import io.github.yagogefaell.asaltamontes.community.service.CommunityService;
import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;

/** T82 (D-064.2–3): zones of the communities, the notice before creating one, the requests and the panel. */
class CommunityZonesIT extends AbstractIntegrationTest {

    @Autowired private JdbcTemplate jdbc;
    @Autowired private CommunityService communityService;
    @Autowired private CommunityModerationService moderation;
    @Autowired private io.github.yagogefaell.asaltamontes.user.export.DataExportService dataExport;

    // ---------------------------------------------------------------- creating

    @Test
    void noCommunityWithoutAnActiveZone() throws Exception {
        UserAccount ana = testData.createUser();
        String inactive = createZone(admin(), testData.uniqueName("Cerrada"), false).get("slug").asText();

        create(ana, Map.of("name", testData.uniqueName("Sin zona"))).andExpect(status().isBadRequest());
        create(ana, Map.of("name", testData.uniqueName("Zona vacía"), "zone", " ")).andExpect(status().isBadRequest());
        create(ana, Map.of("name", testData.uniqueName("Inventada"), "zone", "no-existe")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Esa zona no está en la lista"));
        create(ana, Map.of("name", testData.uniqueName("Inactiva"), "zone", inactive)).andExpect(status().isBadRequest());

        String name = testData.uniqueName("Con zona");
        create(ana, Map.of("name", name, "zone", "vigo")).andExpect(status().isCreated())
                .andExpect(jsonPath("$.zone.slug").value("vigo"))
                .andExpect(jsonPath("$.zone.name").value("Vigo"))
                .andExpect(jsonPath("$.zone.id").doesNotExist());
        assertThat(jdbc.queryForObject("SELECT z.slug FROM communities c JOIN zones z ON z.id = c.zone_id WHERE c.name = ?",
                String.class, name)).isEqualTo("vigo");
    }

    @Test
    void everyoneListsTheActiveZones_withoutInternalIdsOrCoordinates() throws Exception {
        UserAccount admin = admin();
        String hidden = createZone(admin, testData.uniqueName("Oculta"), false).get("slug").asText();

        JsonNode zones = read(mockMvc.perform(get("/api/zones").with(auth.bearer(testData.createUser())))
                .andExpect(status().isOk()));
        List<String> slugs = new ArrayList<>();
        zones.forEach(z -> slugs.add(z.get("slug").asText()));
        assertThat(slugs).contains("vigo", "madeira").doesNotContain(hidden);
        JsonNode vigo = zones.get(slugs.indexOf("vigo"));
        assertThat(vigo.get("country").asText()).isEqualTo("ES");
        assertThat(vigo.has("id")).isFalse();
        assertThat(vigo.has("centerLat")).isFalse();
        mockMvc.perform(get("/api/zones")).andExpect(status().isUnauthorized());
    }

    // ---------------------------------------------------------------- the notice (D-064.3)

    @Test
    void theCommunitiesOfTheZone_verifiedFirst_withoutDeletedOrBannedOnes() throws Exception {
        String zone = createZone(admin(), testData.uniqueName("Aviso"), true).get("slug").asText();
        UserAccount me = testData.createUser();
        Community big = inZone(testData.createCommunity(testData.createUser()), zone);
        jdbc.update("UPDATE communities SET member_count = 50 WHERE id = ?", big.getId());
        Community official = inZone(testData.createCommunity(testData.createUser()), zone);
        jdbc.update("UPDATE communities SET verified_at = now() WHERE id = ?", official.getId());
        UserAccount owner = testData.createUser();
        Community banned = inZone(testData.createCommunity(owner), zone);
        communityService.joinCommunity(banned.getPublicId(), me);
        moderation.ban(banned.getPublicId(), me.getUsername(), null, owner);
        UserAccount deletedOwner = testData.createUser();
        Community deleted = inZone(testData.createCommunity(deletedOwner), zone);
        communityService.deleteCommunity(deleted.getPublicId(), deletedOwner);
        testData.createCommunity(testData.createUser()); // Vigo, not this zone

        JsonNode list = read(mockMvc.perform(get("/api/zones/" + zone + "/communities").with(auth.bearer(me)))
                .andExpect(status().isOk()));
        List<String> slugs = new ArrayList<>();
        list.forEach(c -> slugs.add(c.get("slug").asText()));
        assertThat(slugs).containsExactly(official.getSlug(), big.getSlug());
        assertThat(list.get(0).get("verified").asBoolean()).isTrue();
        assertThat(list.get(0).get("id").asText()).isEqualTo(official.getPublicId().toString());

        mockMvc.perform(get("/api/zones/no-existe/communities").with(auth.bearer(me))).andExpect(status().isNotFound());
    }

    // ---------------------------------------------------------------- captains change it

    @Test
    void theCaptainsMoveItToAnotherZone_notToNone() throws Exception {
        UserAccount owner = testData.createUser();
        UserAccount mod = testData.createUser();
        UserAccount member = testData.createUser();
        Community community = testData.createCommunity(owner);
        communityService.joinCommunity(community.getPublicId(), mod);
        communityService.joinCommunity(community.getPublicId(), member);
        jdbc.update("UPDATE community_members SET role = 'MODERATOR' WHERE user_account_id = ? AND community_id = ?",
                mod.getId(), community.getId());

        // Like any edit by a member who is not a captain: the 404 of the moderation (requireStaff)
        edit(member, community, "{\"zone\":\"madeira\"}").andExpect(status().isNotFound());
        edit(mod, community, "{\"zone\":null}").andExpect(status().isBadRequest());
        edit(mod, community, "{\"zone\":\"no-existe\"}").andExpect(status().isBadRequest());
        edit(mod, community, "{\"zone\":\"madeira\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.zone.slug").value("madeira"));
        mockMvc.perform(get("/api/communities/" + community.getSlug()).with(auth.bearer(member)))
                .andExpect(jsonPath("$.zone.slug").value("madeira"));

        // An old community without zone shows null, and a captain places it
        jdbc.update("UPDATE communities SET zone_id = NULL WHERE id = ?", community.getId());
        mockMvc.perform(get("/api/communities/" + community.getSlug()).with(auth.bearer(owner)))
                .andExpect(jsonPath("$.zone").isEmpty());
        edit(owner, community, "{\"zone\":\"vigo\"}").andExpect(status().isOk()).andExpect(jsonPath("$.zone.slug").value("vigo"));
    }

    // ---------------------------------------------------------------- «Mi zona no está»

    @Test
    void aRequestReachesThePanel_andAnAdminResolvesIt() throws Exception {
        UserAccount ana = testData.createUser();
        String place = testData.uniqueName("Ourense");

        mockMvc.perform(post("/api/zones/requests").with(auth.bearer(ana)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"\"}")).andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/zones/requests").with(auth.bearer(ana)).contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("name", "  " + place + "  ")))).andExpect(status().isCreated());

        UserAccount admin = admin();
        JsonNode row = findRequest(admin, place);
        assertThat(row).isNotNull();
        assertThat(row.get("requesterUsername").asText()).isEqualTo(ana.getUsername());
        String id = row.get("id").asText();

        UserAccount mod = staff("MODERATOR");
        for (UserAccount who : new UserAccount[] {ana, mod}) {
            mockMvc.perform(get("/api/admin/zone-requests").with(auth.bearer(who))).andExpect(status().isForbidden());
            mockMvc.perform(post("/api/admin/zone-requests/" + id + "/resolve").with(auth.bearer(who))).andExpect(status().isForbidden());
        }

        mockMvc.perform(post("/api/admin/zone-requests/" + id + "/resolve").with(auth.bearer(admin))).andExpect(status().isNoContent());
        mockMvc.perform(post("/api/admin/zone-requests/" + id + "/resolve").with(auth.bearer(admin))).andExpect(status().isConflict());
        assertThat(findRequest(admin, place)).isNull();
    }

    @Test
    void aNameLeftBlankOrTooLongByNormalizing_is400_andHerRequestsAreInHerDataExport() throws Exception {
        UserAccount ana = testData.createUser();
        mockMvc.perform(post("/api/zones/requests").with(auth.bearer(ana)).contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("name", "\u200B")))).andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/zones/requests").with(auth.bearer(ana)).contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("name", "\uFDFA".repeat(10))))).andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/admin/zones").with(auth.bearer(admin())).contentType(MediaType.APPLICATION_JSON)
                .content(json(zoneBody("\uFDFA".repeat(10), true)))).andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/zones/requests").with(auth.bearer(ana)).contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("name", "Lugo")))).andExpect(status().isCreated());
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        dataExport.write(ana.getId(), out);
        JsonNode requests = objectMapper.readTree(out.toByteArray()).get("zoneRequests");
        assertThat(requests).hasSize(1);
        assertThat(requests.get(0).get("name").asText()).isEqualTo("Lugo");
        assertThat(requests.get(0).get("status").asText()).isEqualTo("PENDING");
        assertThat(requests.get(0).get("id").isTextual()).isTrue();
    }

    @Test
    void theQueueIsPagedWithAnOpaqueCursor() throws Exception {
        UserAccount admin = admin();
        // Resolve what other tests left, so the page holds only these
        jdbc.update("UPDATE zone_requests SET status = 'RESOLVED' WHERE status = 'PENDING'");
        for (int i = 0; i < 3; i++) {
            mockMvc.perform(post("/api/zones/requests").with(auth.bearer(testData.createUser())).contentType(MediaType.APPLICATION_JSON)
                    .content(json(Map.of("name", "Zona " + i)))).andExpect(status().isCreated());
        }
        JsonNode first = read(mockMvc.perform(get("/api/admin/zone-requests?limit=2").with(auth.bearer(admin))).andExpect(status().isOk()));
        assertThat(first.get("items")).hasSize(2);
        String next = first.get("nextBefore").asText();
        JsonNode second = read(mockMvc.perform(get("/api/admin/zone-requests?limit=2&before=" + next).with(auth.bearer(admin)))
                .andExpect(status().isOk()));
        assertThat(second.get("items")).hasSize(1);
        assertThat(second.get("items").get(0).get("name").asText()).isEqualTo("Zona 2");
        assertThat(second.get("nextBefore").isNull()).isTrue();
        mockMvc.perform(get("/api/admin/zone-requests?before=nope").with(auth.bearer(admin))).andExpect(status().isBadRequest());
    }

    // ---------------------------------------------------------------- panel: the list of zones

    @Test
    void onlyAnAdminKeepsTheList() throws Exception {
        UserAccount admin = admin();
        String name = testData.uniqueName("Coruña");
        Map<String, Object> body = zoneBody(name, true);

        for (UserAccount who : new UserAccount[] {testData.createUser(), staff("MODERATOR")}) {
            mockMvc.perform(get("/api/admin/zones").with(auth.bearer(who))).andExpect(status().isForbidden());
            mockMvc.perform(post("/api/admin/zones").with(auth.bearer(who)).contentType(MediaType.APPLICATION_JSON)
                    .content(json(body))).andExpect(status().isForbidden());
        }

        JsonNode created = createZone(admin, name, true);
        String id = created.get("id").asText();
        assertThat(created.get("country").asText()).isEqualTo("ES");
        assertThat(created.get("communityCount").asLong()).isZero();
        mockMvc.perform(post("/api/admin/zones").with(auth.bearer(admin)).contentType(MediaType.APPLICATION_JSON)
                .content(json(zoneBody(name.toUpperCase(), true)))).andExpect(status().isConflict());
        Map<String, Object> invalid = new HashMap<>(body);
        invalid.put("radiusKm", 0);
        mockMvc.perform(post("/api/admin/zones").with(auth.bearer(admin)).contentType(MediaType.APPLICATION_JSON)
                .content(json(invalid))).andExpect(status().isBadRequest());

        // Renamed and deactivated: the slug stays
        Map<String, Object> edit = zoneBody(name + " ciudad", false);
        mockMvc.perform(put("/api/admin/zones/" + id).with(auth.bearer(admin)).contentType(MediaType.APPLICATION_JSON)
                .content(json(edit))).andExpect(status().isOk())
                .andExpect(jsonPath("$.slug").value(created.get("slug").asText()))
                .andExpect(jsonPath("$.name").value(name + " ciudad"))
                .andExpect(jsonPath("$.active").value(false));

        // In use: it cannot be deleted
        String usedSlug = createZone(admin, testData.uniqueName("En uso"), true).get("slug").asText();
        Community community = inZone(testData.createCommunity(testData.createUser()), usedSlug);
        String usedId = jdbc.queryForObject("SELECT public_id::text FROM zones WHERE slug = ?", String.class, usedSlug);
        mockMvc.perform(delete("/api/admin/zones/" + usedId).with(auth.bearer(admin))).andExpect(status().isConflict());
        JsonNode all = read(mockMvc.perform(get("/api/admin/zones").with(auth.bearer(admin))).andExpect(status().isOk()));
        all.forEach(z -> {
            if (z.get("slug").asText().equals(usedSlug)) {
                assertThat(z.get("communityCount").asLong()).isEqualTo(1);
            }
        });
        assertThat(community.getId()).isNotNull();

        mockMvc.perform(delete("/api/admin/zones/" + id).with(auth.bearer(admin))).andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/admin/zones/" + id).with(auth.bearer(admin))).andExpect(status().isNotFound());
    }

    // ---------------------------------------------------------------- helpers

    private ResultActions create(UserAccount user, Map<String, Object> body) throws Exception {
        return mockMvc.perform(post("/api/communities").with(auth.bearer(user)).contentType(MediaType.APPLICATION_JSON)
                .content(json(body)));
    }

    private ResultActions edit(UserAccount user, Community community, String body) throws Exception {
        return mockMvc.perform(patch("/api/communities/" + community.getSlug()).with(auth.bearer(user))
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private Community inZone(Community community, String zoneSlug) {
        jdbc.update("UPDATE communities SET zone_id = (SELECT id FROM zones WHERE slug = ?) WHERE id = ?", zoneSlug, community.getId());
        return community;
    }

    private static Map<String, Object> zoneBody(String name, boolean active) {
        return Map.of("name", name, "centerLat", 43.3623, "centerLng", -8.4115, "radiusKm", 20, "country", "es", "active", active);
    }

    private JsonNode createZone(UserAccount admin, String name, boolean active) throws Exception {
        return read(mockMvc.perform(post("/api/admin/zones").with(auth.bearer(admin)).contentType(MediaType.APPLICATION_JSON)
                .content(json(zoneBody(name, active)))).andExpect(status().isCreated()));
    }

    private JsonNode findRequest(UserAccount admin, String place) throws Exception {
        String before = null;
        do {
            JsonNode page = read(mockMvc.perform(get("/api/admin/zone-requests?limit=50" + (before == null ? "" : "&before=" + before))
                    .with(auth.bearer(admin))).andExpect(status().isOk()));
            for (JsonNode item : page.get("items")) {
                if (item.get("name").asText().equals(place)) {
                    return item;
                }
            }
            before = page.get("nextBefore").isNull() ? null : page.get("nextBefore").asText();
        } while (before != null);
        return null;
    }

    private JsonNode read(ResultActions result) throws Exception {
        return objectMapper.readTree(result.andReturn().getResponse().getContentAsString());
    }

    private UserAccount admin() {
        return staff("ADMIN");
    }

    private UserAccount staff(String role) {
        UserAccount user = testData.createUser();
        jdbc.update("UPDATE users SET role = ? WHERE id = ?", role, user.getId());
        return user;
    }
}
