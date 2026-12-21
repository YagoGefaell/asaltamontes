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
import io.github.yagogefaell.asaltamontes.community.dto.CreateCommunityDto;
import io.github.yagogefaell.asaltamontes.community.dto.PlaceInputDto;
import io.github.yagogefaell.asaltamontes.community.service.CommunityModerationService;
import io.github.yagogefaell.asaltamontes.community.service.CommunityService;
import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;

/**
 * T82 (D-081): the place of the communities, the zone the backend gives them from it, the communities offered while
 * creating one and the zones of the panel. The tests share the database, so each one works in its own patch of the
 * Atlantic, far from the others and from the (0, 0) of the test communities.
 */
class CommunityZonesIT extends AbstractIntegrationTest {

    @Autowired private JdbcTemplate jdbc;
    @Autowired private CommunityService communityService;
    @Autowired private CommunityModerationService moderation;

    // ---------------------------------------------------------------- creating

    @Test
    void noCommunityWithoutAPlace_andItsZoneComesFromIt() throws Exception {
        UserAccount ana = testData.createUser();
        String zone = createZone(admin(), testData.uniqueName("Isla A"), 10.0, -30.0, 20, true).get("slug").asText();

        create(ana, Map.of("name", testData.uniqueName("Sin lugar"))).andExpect(status().isBadRequest());
        create(ana, Map.of("name", testData.uniqueName("Sin centro"), "place", Map.of("name", "Pueblo", "country", "ES")))
                .andExpect(status().isBadRequest());
        create(ana, Map.of("name", testData.uniqueName("País raro"), "place", place("Pueblo", "ESP", 10.0, -30.0)))
                .andExpect(status().isBadRequest());
        create(ana, Map.of("name", testData.uniqueName("Sin nombre"), "place", place("​", "ES", 10.0, -30.0)))
                .andExpect(status().isBadRequest());

        // A precise point is kept with 2 decimals (about 1 km): never anybody's position
        String name = testData.uniqueName("En la isla");
        create(ana, Map.of("name", name, "place", place("Pueblo A", "es", 10.054321, -30.018765))).andExpect(status().isCreated())
                .andExpect(jsonPath("$.zone.slug").value(zone))
                .andExpect(jsonPath("$.zone.id").doesNotExist())
                .andExpect(jsonPath("$.city").value("Pueblo A"))
                .andExpect(jsonPath("$.place.name").value("Pueblo A"))
                .andExpect(jsonPath("$.place.country").value("ES"))
                .andExpect(jsonPath("$.place.latitude").value(10.05))
                .andExpect(jsonPath("$.place.longitude").value(-30.02));
        assertThat(jdbc.queryForObject("SELECT latitude FROM communities WHERE name = ?", Double.class, name)).isEqualTo(10.05);

        // Outside every zone it is created all the same, without zone
        create(ana, Map.of("name", testData.uniqueName("Lejos"), "place", place("Pueblo B", "ES", 11.0, -31.0)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.zone").isEmpty())
                .andExpect(jsonPath("$.place.name").value("Pueblo B"));
    }

    @Test
    void thePointGoesToTheNearestActiveZoneThatHoldsIt() throws Exception {
        UserAccount admin = admin();
        // Both hold (12.0, -32.1): the second is nearer. The inactive one, nearest of all, does not count
        createZone(admin, testData.uniqueName("Grande"), 12.0, -32.4, 60, true);
        String near = createZone(admin, testData.uniqueName("Cerca"), 12.0, -32.0, 30, true).get("slug").asText();
        createZone(admin, testData.uniqueName("Cerrada"), 12.0, -32.1, 30, false);

        Community community = communityService.create(new CreateCommunityDto(testData.uniqueName("Punto"), null, null, null,
                new PlaceInputDto("Pueblo C", null, "ES", 12.0, -32.1)), testData.createUser());
        assertThat(zoneOf(community)).isEqualTo(near);
    }

    // ---------------------------------------------------------------- the communities near (D-064.3)

    @Test
    void theCommunitiesNearATown_verifiedFirst_withoutFarDeletedOrBannedOnes() throws Exception {
        // A wide zone (60 km): one of its communities is farther than the 20 km of «near», and is still offered
        String zone = createZone(admin(), testData.uniqueName("Ancha"), 14.0, -34.0, 60, true).get("slug").asText();
        UserAccount me = testData.createUser();
        Community big = at(14.05, -34.0);
        jdbc.update("UPDATE communities SET member_count = 50 WHERE id = ?", big.getId());
        Community nearest = at(14.0, -34.0);
        Community official = at(14.1, -34.1);
        jdbc.update("UPDATE communities SET verified_at = now() WHERE id = ?", official.getId());
        Community sameZoneFar = at(14.4, -34.0); // ~44 km, in the zone
        Community oldWithoutPlace = testData.createCommunity(testData.createUser());
        jdbc.update("UPDATE communities SET latitude = NULL, longitude = NULL, country = NULL, zone_id = (SELECT id FROM zones WHERE slug = ?) WHERE id = ?",
                zone, oldWithoutPlace.getId());
        Community far = at(15.5, -34.0); // ~170 km, outside the zone
        UserAccount owner = testData.createUser();
        Community banned = at(14.0, -34.01, owner);
        communityService.joinCommunity(banned.getPublicId(), me);
        moderation.ban(banned.getPublicId(), me.getUsername(), null, owner);
        UserAccount deletedOwner = testData.createUser();
        Community deleted = at(14.0, -34.02, deletedOwner);
        communityService.deleteCommunity(deleted.getPublicId(), deletedOwner);

        JsonNode list = near(me, 14.0, -34.0);
        assertThat(slugs(list)).containsExactly(official.getSlug(), nearest.getSlug(), big.getSlug(), sameZoneFar.getSlug(),
                oldWithoutPlace.getSlug());
        assertThat(list.get(0).get("verified").asBoolean()).isTrue();
        assertThat(list.get(0).get("id").asText()).isEqualTo(official.getPublicId().toString());
        assertThat(slugs(list)).doesNotContain(far.getSlug());

        // Outside every zone, only the distance counts
        Community lonely = at(16.5, -20.0);
        Community lonelyFar = at(16.5, -20.5); // ~53 km
        assertThat(slugs(near(me, 16.5, -20.05))).containsExactly(lonely.getSlug()).doesNotContain(lonelyFar.getSlug());

        mockMvc.perform(get("/api/places/communities").param("lat", "95").param("lng", "0").with(auth.bearer(me)))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/places/communities").param("lat", "x").param("lng", "0").with(auth.bearer(me)))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/places/communities").param("lat", "14").param("lng", "-34")).andExpect(status().isUnauthorized());
    }

    // ---------------------------------------------------------------- the panel places them again

    @Test
    void creatingOrEditingAZone_placesTheCommunitiesWithAPlaceAgain() throws Exception {
        UserAccount admin = admin();
        Community community = at(18.0, -38.15); // ~16 km from the centre below
        Community old = testData.createCommunity(testData.createUser());
        assertThat(zoneOf(community)).isNull();

        JsonNode created = createZone(admin, testData.uniqueName("Crece"), 18.0, -38.0, 10, true);
        String id = created.get("id").asText();
        String slug = created.get("slug").asText();
        assertThat(zoneOf(community)).isNull();
        jdbc.update("UPDATE communities SET latitude = NULL, longitude = NULL, country = NULL, zone_id = (SELECT id FROM zones WHERE slug = ?) WHERE id = ?",
                slug, old.getId());

        update(admin, id, zoneBody(created.get("name").asText(), 18.0, -38.0, 25, true))
                .andExpect(jsonPath("$.communityCount").value(2));
        assertThat(zoneOf(community)).isEqualTo(slug);

        // Deactivated: the one with a place leaves it; the old one without place keeps the zone of its name
        update(admin, id, zoneBody(created.get("name").asText(), 18.0, -38.0, 25, false));
        assertThat(zoneOf(community)).isNull();
        assertThat(zoneOf(old)).isEqualTo(slug);
    }

    // ---------------------------------------------------------------- captains change it

    @Test
    void theCaptainsChangeThePlace_notToNone_andTheZoneFollows() throws Exception {
        String zone = createZone(admin(), testData.uniqueName("Destino"), 20.0, -40.0, 20, true).get("slug").asText();
        UserAccount owner = testData.createUser();
        UserAccount mod = testData.createUser();
        UserAccount member = testData.createUser();
        Community community = testData.createCommunity(owner);
        communityService.joinCommunity(community.getPublicId(), mod);
        communityService.joinCommunity(community.getPublicId(), member);
        jdbc.update("UPDATE community_members SET role = 'MODERATOR' WHERE user_account_id = ? AND community_id = ?",
                mod.getId(), community.getId());
        String there = json(Map.of("place", place("Pueblo D", "ES", 20.01, -40.01)));

        // Like any edit by a member who is not a captain: the 404 of the moderation (requireStaff)
        edit(member, community, there).andExpect(status().isNotFound());
        edit(mod, community, "{\"place\":null}").andExpect(status().isBadRequest());
        edit(mod, community, "{\"place\":{\"name\":\"Pueblo\",\"country\":\"ES\",\"latitude\":\"x\",\"longitude\":1}}")
                .andExpect(status().isBadRequest());
        edit(mod, community, json(Map.of("place", place("x".repeat(500), "ES", 20.0, -40.0)))).andExpect(status().isBadRequest());
        edit(mod, community, json(Map.of("place", place("Pueblo\u0000", "ES", 20.0, -40.0)))).andExpect(status().isOk())
                .andExpect(jsonPath("$.place.name").value("Pueblo"));
        // The zone is not picked: sending one changes nothing
        edit(mod, community, "{\"zone\":\"madeira\"}").andExpect(status().isOk()).andExpect(jsonPath("$.zone.slug").value(zone));
        edit(mod, community, there).andExpect(status().isOk())
                .andExpect(jsonPath("$.zone.slug").value(zone))
                .andExpect(jsonPath("$.place.name").value("Pueblo D"))
                .andExpect(jsonPath("$.city").value("Pueblo D"));
        mockMvc.perform(get("/api/communities/" + community.getSlug()).with(auth.bearer(member)))
                .andExpect(jsonPath("$.zone.slug").value(zone))
                .andExpect(jsonPath("$.place.latitude").value(20.01));

        // The city as plain text no longer names the town of the centre: the place goes, the zone stays
        edit(owner, community, "{\"city\":\"Otra\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.place").isEmpty())
                .andExpect(jsonPath("$.zone.slug").value(zone));
    }

    // ---------------------------------------------------------------- panel: the list of zones

    @Test
    void onlyAnAdminKeepsTheList() throws Exception {
        UserAccount admin = admin();
        String name = testData.uniqueName("Coruña");
        Map<String, Object> body = zoneBody(name, 22.0, -42.0, 20, true);

        for (UserAccount who : new UserAccount[] {testData.createUser(), staff("MODERATOR")}) {
            mockMvc.perform(get("/api/admin/zones").with(auth.bearer(who))).andExpect(status().isForbidden());
            mockMvc.perform(post("/api/admin/zones").with(auth.bearer(who)).contentType(MediaType.APPLICATION_JSON)
                    .content(json(body))).andExpect(status().isForbidden());
        }

        JsonNode created = createZone(admin, name, 22.0, -42.0, 20, true);
        String id = created.get("id").asText();
        assertThat(created.get("country").asText()).isEqualTo("ES");
        assertThat(created.get("communityCount").asLong()).isZero();
        assertThat(created.get("deletable").asBoolean()).isTrue();
        mockMvc.perform(post("/api/admin/zones").with(auth.bearer(admin)).contentType(MediaType.APPLICATION_JSON)
                .content(json(zoneBody(name.toUpperCase(), 22.0, -42.0, 20, true)))).andExpect(status().isConflict());
        Map<String, Object> invalid = new HashMap<>(body);
        invalid.put("radiusKm", 0);
        mockMvc.perform(post("/api/admin/zones").with(auth.bearer(admin)).contentType(MediaType.APPLICATION_JSON)
                .content(json(invalid))).andExpect(status().isBadRequest());
        // Left blank or too long by normalizing
        mockMvc.perform(post("/api/admin/zones").with(auth.bearer(admin)).contentType(MediaType.APPLICATION_JSON)
                .content(json(zoneBody("ﷺ".repeat(10), 22.0, -42.0, 20, true)))).andExpect(status().isBadRequest());

        // Renamed and deactivated: the slug stays
        update(admin, id, zoneBody(name + " ciudad", 22.0, -42.0, 20, false))
                .andExpect(jsonPath("$.slug").value(created.get("slug").asText()))
                .andExpect(jsonPath("$.name").value(name + " ciudad"))
                .andExpect(jsonPath("$.active").value(false));

        // In use: it cannot be deleted
        JsonNode used = createZone(admin, testData.uniqueName("En uso"), 22.5, -42.5, 20, true);
        at(22.5, -42.5);
        mockMvc.perform(delete("/api/admin/zones/" + used.get("id").asText()).with(auth.bearer(admin))).andExpect(status().isConflict());
        JsonNode all = read(mockMvc.perform(get("/api/admin/zones").with(auth.bearer(admin))).andExpect(status().isOk()));
        boolean seen = false;
        for (JsonNode z : all) {
            if (z.get("slug").asText().equals(used.get("slug").asText())) {
                assertThat(z.get("communityCount").asLong()).isEqualTo(1);
                assertThat(z.get("deletable").asBoolean()).isFalse();
                seen = true;
            }
        }
        assertThat(seen).isTrue();

        mockMvc.perform(delete("/api/admin/zones/" + id).with(auth.bearer(admin))).andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/admin/zones/" + id).with(auth.bearer(admin))).andExpect(status().isNotFound());
    }

    @Test
    void aZoneWithOnlyADeletedCommunity_showsNoneButIsNotOfferedForDeletion() throws Exception {
        // BUG-215: the deleted community keeps its zone_id, so the zone cannot be deleted though it counts 0
        UserAccount admin = admin();
        JsonNode zone = createZone(admin, testData.uniqueName("Con borrada"), 23.5, -43.5, 20, true);
        UserAccount owner = testData.createUser();
        Community gone = at(23.5, -43.5, owner);
        communityService.deleteCommunity(gone.getPublicId(), owner);

        JsonNode all = read(mockMvc.perform(get("/api/admin/zones").with(auth.bearer(admin))).andExpect(status().isOk()));
        boolean seen = false;
        for (JsonNode z : all) {
            if (z.get("id").asText().equals(zone.get("id").asText())) {
                assertThat(z.get("communityCount").asLong()).isZero();
                assertThat(z.get("deletable").asBoolean()).isFalse();
                seen = true;
            }
        }
        assertThat(seen).isTrue();
        update(admin, zone.get("id").asText(), zoneBody(zone.get("name").asText(), 23.5, -43.5, 20, true))
                .andExpect(jsonPath("$.communityCount").value(0))
                .andExpect(jsonPath("$.deletable").value(false));
        mockMvc.perform(delete("/api/admin/zones/" + zone.get("id").asText()).with(auth.bearer(admin)))
                .andExpect(status().isConflict());
    }

    @Test
    void theRequestsForAMissingZoneAreGone() throws Exception {
        UserAccount ana = testData.createUser();
        mockMvc.perform(post("/api/zones/requests").with(auth.bearer(ana)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Lugo\"}")).andExpect(status().isNotFound());
        assertThat(jdbc.queryForObject("SELECT to_regclass('zone_requests') IS NULL", Boolean.class)).isTrue();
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

    private ResultActions update(UserAccount admin, String id, Map<String, Object> body) throws Exception {
        return mockMvc.perform(put("/api/admin/zones/" + id).with(auth.bearer(admin)).contentType(MediaType.APPLICATION_JSON)
                .content(json(body))).andExpect(status().isOk());
    }

    private JsonNode near(UserAccount user, double lat, double lng) throws Exception {
        return read(mockMvc.perform(get("/api/places/communities").param("lat", String.valueOf(lat)).param("lng", String.valueOf(lng))
                .with(auth.bearer(user))).andExpect(status().isOk()));
    }

    private Community at(double lat, double lng) {
        return at(lat, lng, testData.createUser());
    }

    private Community at(double lat, double lng, UserAccount owner) {
        return communityService.create(new CreateCommunityDto(testData.uniqueName("Club"), null, null, null,
                new PlaceInputDto("Pueblo", null, "ES", lat, lng)), owner);
    }

    private String zoneOf(Community community) {
        return jdbc.queryForObject("SELECT z.slug FROM communities c LEFT JOIN zones z ON z.id = c.zone_id WHERE c.id = ?",
                String.class, community.getId());
    }

    private static Map<String, Object> place(String name, String country, double lat, double lng) {
        return Map.of("name", name, "country", country, "latitude", lat, "longitude", lng);
    }

    private static Map<String, Object> zoneBody(String name, double lat, double lng, double radiusKm, boolean active) {
        return Map.of("name", name, "centerLat", lat, "centerLng", lng, "radiusKm", radiusKm, "country", "es", "active", active);
    }

    private JsonNode createZone(UserAccount admin, String name, double lat, double lng, double radiusKm, boolean active) throws Exception {
        return read(mockMvc.perform(post("/api/admin/zones").with(auth.bearer(admin)).contentType(MediaType.APPLICATION_JSON)
                .content(json(zoneBody(name, lat, lng, radiusKm, active)))).andExpect(status().isCreated()));
    }

    private static List<String> slugs(JsonNode list) {
        List<String> slugs = new ArrayList<>();
        list.forEach(c -> slugs.add(c.get("slug").asText()));
        return slugs;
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
