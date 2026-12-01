package io.github.yagogefaell.asaltamontes.event.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;

import com.fasterxml.jackson.databind.JsonNode;

import io.github.yagogefaell.asaltamontes.community.domain.Community;
import io.github.yagogefaell.asaltamontes.community.service.CommunityService;
import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;

/**
 * T61 (brief §4, S-2): the exact meeting point of an approximate event only for those going, its organizer and the staff
 * of its community; the rest see a zone whose centre is the same in every request and every endpoint.
 */
class EventPointVisibilityIT extends AbstractIntegrationTest {

    private static final String POINT = "Portal 5, detrás del bar";
    /** Each event in its own spot of the South Pacific, 1.5° apart: no events of other tests in the box or the circle. */
    private static final AtomicInteger SPOT = new AtomicInteger();

    @Autowired private JdbcTemplate jdbc;
    @Autowired private CommunityService communityService;

    /** Every place where an event leaves the API to someone who did not create it. */
    enum Endpoint { DETAIL, SEARCH_BOX, COMMUNITY, ORGANIZER, UPCOMING_NEAR, ICS }

    /** organizer, going and staff see the point; waitlist, maybe and outsider only the zone. */
    @ParameterizedTest
    @EnumSource(Endpoint.class)
    void approximate_onlyGoingOrganizerAndStaffSeeThePoint(Endpoint endpoint) throws Exception {
        Scene s = scene(false, null);

        for (UserAccount user : List.of(s.organizer, s.going, s.staff)) {
            Seen seen = seen(endpoint, s, user);
            assertThat(seen.name()).as(user.getUsername()).isEqualTo(POINT);
            assertThat(seen.latitude()).isEqualTo(s.lat);
            assertThat(seen.longitude()).isEqualTo(s.lng);
            assertThat(seen.radius()).isNull();
        }
        for (UserAccount user : List.of(s.waitlist, s.maybe, s.outsider)) {
            Seen seen = seen(endpoint, s, user);
            assertThat(seen.name()).as(user.getUsername()).isNull();
            if (endpoint == Endpoint.ICS) {
                assertThat(seen.latitude()).isNull();
                continue;
            }
            assertThat(seen.latitude()).isNotEqualTo(s.lat);
            assertThat(seen.radius()).isEqualTo(500);
            assertThat(metres(seen.latitude(), seen.longitude(), s.lat, s.lng)).isLessThanOrEqualTo(500.5);
        }
    }

    @Test
    void theCentre_isTheSameEverywhere_untilThePointMoves() throws Exception {
        Scene s = scene(false, null);
        Seen first = seen(Endpoint.DETAIL, s, s.outsider);
        for (Endpoint endpoint : List.of(Endpoint.DETAIL, Endpoint.SEARCH_BOX, Endpoint.COMMUNITY, Endpoint.UPCOMING_NEAR)) {
            Seen again = seen(endpoint, s, s.waitlist);
            assertThat(again.latitude()).as(endpoint.name()).isEqualTo(first.latitude());
            assertThat(again.longitude()).isEqualTo(first.longitude());
        }
        edit(s.organizer, s.id, Map.of("title", "Otro título"));
        assertThat(seen(Endpoint.DETAIL, s, s.outsider).latitude()).isEqualTo(first.latitude());

        edit(s.organizer, s.id, Map.of("latitude", s.lat + 0.01));
        Seen moved = seen(Endpoint.DETAIL, s, s.outsider);
        assertThat(moved.latitude()).isNotEqualTo(first.latitude());
        assertThat(metres(moved.latitude(), moved.longitude(), s.lat + 0.01, s.lng)).isLessThanOrEqualTo(500.5);
    }

    @Test
    void joining_returnsTheExactPointRightAway() throws Exception {
        Scene s = scene(false, null);
        UserAccount ana = withZone(s);
        JsonNode before = read(mockMvc.perform(get("/api/events/" + s.id).with(auth.bearer(ana))).andExpect(status().isOk()));
        assertThat(before.get("meetingPointName").isNull()).isTrue();

        // Capacity is full (organizer + going): she lands on the waitlist and still sees only the zone
        JsonNode waiting = read(mockMvc.perform(post("/api/events/" + s.id + "/join").with(auth.bearer(ana))).andExpect(status().isOk()));
        assertThat(waiting.get("myStatus").asText()).isEqualTo("WAITLIST");
        assertThat(waiting.get("meetingPointName").isNull()).isTrue();

        mockMvc.perform(post("/api/events/" + s.id + "/leave").with(auth.bearer(s.going))).andExpect(status().isOk());
        JsonNode promoted = read(mockMvc.perform(get("/api/events/" + s.id).with(auth.bearer(s.waitlist))).andExpect(status().isOk()));
        assertThat(promoted.get("myStatus").asText()).isEqualTo("GOING");
        assertThat(promoted.get("meetingPointName").asText()).isEqualTo(POINT);
        assertThat(promoted.get("approxRadiusM").isNull()).isTrue();
    }

    @Test
    void signedByAVerifiedCommunity_isExactForEverybody_whateverTheRequestSays() throws Exception {
        Scene s = scene(true, "APPROXIMATE");
        assertThat(seen(Endpoint.DETAIL, s, s.outsider).name()).isEqualTo(POINT);
        assertThat(seen(Endpoint.SEARCH_BOX, s, s.outsider).latitude()).isEqualTo(s.lat);
        JsonNode detail = read(mockMvc.perform(get("/api/events/" + s.id).with(auth.bearer(s.outsider))));
        assertThat(detail.get("pointVisibility").asText()).isEqualTo("EXACT");

        edit(s.staff, s.id, Map.of("pointVisibility", "APPROXIMATE"));
        assertThat(seen(Endpoint.DETAIL, s, s.outsider).name()).isEqualTo(POINT);
    }

    @Test
    void herOwnEvent_canShowTheExactPoint_andHideItAgain() throws Exception {
        Scene s = scene(false, "EXACT");
        assertThat(seen(Endpoint.DETAIL, s, s.outsider).name()).isEqualTo(POINT);
        assertThat(seen(Endpoint.SEARCH_BOX, s, s.outsider).latitude()).isEqualTo(s.lat);

        edit(s.organizer, s.id, Map.of("pointVisibility", "APPROXIMATE"));
        Seen hidden = seen(Endpoint.SEARCH_BOX, s, s.outsider);
        assertThat(hidden.name()).isNull();
        assertThat(hidden.latitude()).isNotEqualTo(s.lat);

        Map<String, Object> clear = new LinkedHashMap<>();
        clear.put("pointVisibility", null);
        mockMvc.perform(patch("/api/events/" + s.id).with(auth.bearer(s.organizer))
                .contentType(MediaType.APPLICATION_JSON).content(json(clear))).andExpect(status().isBadRequest());
    }

    @Test
    void theStaff_cannotShowTheExactPointOfHerEvent_butCanHideIt() throws Exception {
        Scene s = scene(false, null);
        mockMvc.perform(patch("/api/events/" + s.id).with(auth.bearer(s.staff)).contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("pointVisibility", "EXACT")))).andExpect(status().isForbidden());
        assertThat(seen(Endpoint.DETAIL, s, s.outsider).name()).isNull();

        edit(s.organizer, s.id, Map.of("pointVisibility", "EXACT"));
        assertThat(seen(Endpoint.DETAIL, s, s.outsider).name()).isEqualTo(POINT);
        edit(s.staff, s.id, Map.of("pointVisibility", "APPROXIMATE"));
        assertThat(seen(Endpoint.DETAIL, s, s.outsider).name()).isNull();
    }

    @Test
    void movingThePoint_keepsTheSameShift_soTheCentresCannotBeAveraged() throws Exception {
        Scene s = scene(false, null);
        Seen first = seen(Endpoint.DETAIL, s, s.outsider);
        double north = metres(s.lat, s.lng, first.latitude(), s.lng) * Math.signum(first.latitude() - s.lat);
        for (double step : new double[] {0.0001, 0.0002, 0.0003}) {
            edit(s.organizer, s.id, Map.of("latitude", s.lat + step));
            Seen moved = seen(Endpoint.DETAIL, s, s.outsider);
            double movedNorth = metres(s.lat + step, s.lng, moved.latitude(), s.lng) * Math.signum(moved.latitude() - (s.lat + step));
            assertThat(movedNorth).isCloseTo(north, org.assertj.core.data.Offset.offset(0.5));
            assertThat(moved.longitude()).isCloseTo(first.longitude(), org.assertj.core.data.Offset.offset(1e-7));
        }
    }

    @Test
    void searching_cannotFindTheHiddenPoint_byItsNameOrByATinyBox() throws Exception {
        Scene s = scene(false, null);
        // A known centre 400 m north, so the box test does not depend on the random draw
        jdbc.update("UPDATE events SET public_latitude = latitude + 0.0036, public_longitude = longitude WHERE public_id = ?", s.id);

        assertThat(searchIds(s.outsider, Map.of("q", "Portal 5"))).doesNotContain(s.id.toString());
        assertThat(searchIds(s.outsider, box(s.lat, s.lng, 0.0005))).doesNotContain(s.id.toString());
        assertThat(searchIds(s.outsider, box(s.lat + 0.0036, s.lng, 0.0005))).contains(s.id.toString());
        // Who goes finds it too by the zone, like everybody, and sees the exact point in the result
        assertThat(searchIds(s.going, box(s.lat + 0.0036, s.lng, 0.0005))).contains(s.id.toString());
    }

    @Test
    void thePointMoving_isToldOnlyToThoseGoing() throws Exception {
        Scene s = scene(false, null);
        edit(s.organizer, s.id, Map.of("meetingPointName", "Fuente nueva"));
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertThat(updatedNoticeTo(s.going)).isEqualTo(1));
        assertThat(updatedNoticeTo(s.waitlist)).isZero();
        assertThat(updatedNoticeTo(s.maybe)).isZero();

        // The time is for everybody in it
        edit(s.organizer, s.id, Map.of("startsAt", Instant.now().plus(Duration.ofDays(4)).truncatedTo(ChronoUnit.SECONDS).toString()));
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertThat(updatedNoticeTo(s.waitlist)).isEqualTo(1));
    }

    // --- scene ---------------------------------------------------------------------------------------------------------

    /** A public event in a community, 2 places: the organizer (a member) and «going»; then waitlist, maybe and outsider. */
    private record Scene(UUID id, double lat, double lng, Community community, UserAccount organizer, UserAccount going,
            UserAccount waitlist, UserAccount maybe, UserAccount outsider, UserAccount staff) {}

    private Scene scene(boolean signedByVerifiedCommunity, String pointVisibility) throws Exception {
        int n = SPOT.getAndIncrement();
        double lat = -60 + 1.5 * (n % 10);
        double lng = -150 + 1.5 * (n / 10);
        UserAccount staff = testData.createUser();
        Community community = testData.createCommunity(staff);
        if (signedByVerifiedCommunity) {
            jdbc.update("UPDATE communities SET verified_at = now() WHERE id = ?", community.getId());
        }
        UserAccount organizer = signedByVerifiedCommunity ? staff : testData.createUser();
        if (!signedByVerifiedCommunity) {
            communityService.joinCommunity(community.getPublicId(), organizer);
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("title", testData.uniqueName("Quedada"));
        body.put("type", "MEETUP");
        body.put("timezone", "Europe/Madrid");
        body.put("startsAt", Instant.now().plus(Duration.ofDays(2)).truncatedTo(ChronoUnit.SECONDS).toString());
        body.put("meetingPointName", POINT);
        body.put("latitude", lat);
        body.put("longitude", lng);
        body.put("city", "Vigo");
        body.put("distanceKm", 8);
        body.put("level", "ALL");
        body.put("terrain", "MIXED");
        body.put("capacity", 2);
        body.put("communityId", community.getPublicId());
        body.put("visibility", "PUBLIC");
        body.put("hostedByCommunity", signedByVerifiedCommunity);
        body.put("publish", true);
        if (pointVisibility != null) {
            body.put("pointVisibility", pointVisibility);
        }
        JsonNode created = read(mockMvc.perform(post("/api/events").with(auth.bearer(organizer))
                .contentType(MediaType.APPLICATION_JSON).content(json(body))).andExpect(status().isCreated()));
        UUID id = UUID.fromString(created.get("id").asText());
        Scene partial = new Scene(id, lat, lng, community, organizer, null, null, null, null, staff);

        UserAccount going = withZone(partial);
        UserAccount waitlist = withZone(partial);
        UserAccount maybe = withZone(partial);
        UserAccount outsider = withZone(partial);
        if (!signedByVerifiedCommunity) {
            mockMvc.perform(post("/api/events/" + id + "/join").with(auth.bearer(going))).andExpect(status().isOk());
            mockMvc.perform(post("/api/events/" + id + "/join").with(auth.bearer(waitlist))).andExpect(status().isOk());
        }
        mockMvc.perform(post("/api/events/" + id + "/maybe").with(auth.bearer(maybe))).andExpect(status().isOk());
        for (UserAccount u : List.of(organizer, staff)) {
            jdbc.update("UPDATE user_profiles SET city = 'Zona', home_lat = ?, home_lng = ? WHERE user_id = ?", lat, lng, u.getId());
        }
        return new Scene(id, lat, lng, community, organizer, going, waitlist, maybe, outsider, staff);
    }

    private UserAccount withZone(Scene s) {
        UserAccount user = testData.createUser();
        jdbc.update("UPDATE user_profiles SET city = 'Zona', home_lat = ?, home_lng = ? WHERE user_id = ?", s.lat, s.lng, user.getId());
        return user;
    }

    // --- what each endpoint shows ---------------------------------------------------------------------------------------

    private record Seen(String name, Double latitude, Double longitude, Integer radius) {}

    private Seen seen(Endpoint endpoint, Scene s, UserAccount user) throws Exception {
        return switch (endpoint) {
            case DETAIL -> fromNode(read(mockMvc.perform(get("/api/events/" + s.id).with(auth.bearer(user))).andExpect(status().isOk())));
            case SEARCH_BOX -> find(read(mockMvc.perform(get("/api/events").with(auth.bearer(user))
                    .param("minLat", String.valueOf(s.lat - 0.1)).param("maxLat", String.valueOf(s.lat + 0.1))
                    .param("minLng", String.valueOf(s.lng - 0.1)).param("maxLng", String.valueOf(s.lng + 0.1)))
                    .andExpect(status().isOk())).get("content"), s.id);
            case COMMUNITY -> find(read(mockMvc.perform(get("/api/communities/" + s.community.getSlug() + "/events").with(auth.bearer(user)))
                    .andExpect(status().isOk())).get("content"), s.id);
            case ORGANIZER -> find(read(mockMvc.perform(get("/api/users/" + s.organizer.getUsername() + "/events").with(auth.bearer(user)))
                    .andExpect(status().isOk())).get("content"), s.id);
            case UPCOMING_NEAR -> find(read(mockMvc.perform(get("/api/events/upcoming-near").with(auth.bearer(user)))
                    .andExpect(status().isOk())).get("events"), s.id);
            case ICS -> {
                String ics = mockMvc.perform(get("/api/events/" + s.id + ".ics").with(auth.bearer(user)))
                        .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
                boolean exact = ics.contains("GEO:");
                yield new Seen(ics.contains("Portal 5") ? POINT : null, exact ? s.lat : null, exact ? s.lng : null, null);
            }
        };
    }

    private static Seen find(JsonNode items, UUID id) {
        for (JsonNode item : items) {
            if (item.get("id").asText().equals(id.toString())) {
                return fromNode(item);
            }
        }
        throw new AssertionError("Event " + id + " not in " + items);
    }

    private static Seen fromNode(JsonNode n) {
        return new Seen(n.get("meetingPointName").isNull() ? null : n.get("meetingPointName").asText(),
                n.get("latitude").isNull() ? null : n.get("latitude").asDouble(),
                n.get("longitude").isNull() ? null : n.get("longitude").asDouble(),
                n.get("approxRadiusM").isNull() ? null : n.get("approxRadiusM").asInt());
    }

    // --- helpers ----------------------------------------------------------------------------------------------------------

    private JsonNode read(org.springframework.test.web.servlet.ResultActions result) throws Exception {
        return objectMapper.readTree(result.andReturn().getResponse().getContentAsString());
    }

    private void edit(UserAccount user, UUID id, Map<String, Object> changes) throws Exception {
        mockMvc.perform(patch("/api/events/" + id).with(auth.bearer(user))
                .contentType(MediaType.APPLICATION_JSON).content(json(changes))).andExpect(status().isOk());
    }

    private List<String> searchIds(UserAccount user, Map<String, String> params) throws Exception {
        var request = get("/api/events").with(auth.bearer(user)).param("size", "50");
        params.forEach(request::param);
        List<String> ids = new java.util.ArrayList<>();
        read(mockMvc.perform(request).andExpect(status().isOk())).get("content").forEach(n -> ids.add(n.get("id").asText()));
        return ids;
    }

    private static Map<String, String> box(double lat, double lng, double half) {
        return Map.of("minLat", String.valueOf(lat - half), "maxLat", String.valueOf(lat + half),
                "minLng", String.valueOf(lng - half), "maxLng", String.valueOf(lng + half));
    }

    private int updatedNoticeTo(UserAccount user) {
        return jdbc.queryForObject("SELECT count(*) FROM notifications WHERE recipient_id = ? AND type = 'EVENT_UPDATED'",
                Integer.class, user.getId());
    }

    private static double metres(double lat1, double lng1, double lat2, double lng2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double a = Math.pow(Math.sin(dLat / 2), 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.pow(Math.sin(dLng / 2), 2);
        return 2 * 6_371_000 * Math.asin(Math.min(1, Math.sqrt(a)));
    }
}
