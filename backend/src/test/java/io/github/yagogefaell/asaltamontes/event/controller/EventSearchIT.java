package io.github.yagogefaell.asaltamontes.event.controller;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;

import io.github.yagogefaell.asaltamontes.community.domain.Community;
import io.github.yagogefaell.asaltamontes.community.service.CommunityService;
import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import io.github.yagogefaell.asaltamontes.user.service.BlockService;

/**
 * T15c: filters of GET /api/events and GET /api/communities/{slug}/events. Every test uses its own city or
 * community so the events of other tests do not get in the way.
 */
class EventSearchIT extends AbstractIntegrationTest {

    @Autowired private CommunityService communityService;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private BlockService blocks;

    private static final Instant BASE = Instant.now().plus(10, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);

    @Test
    void hugePageNumber_returnsAnEmptyPage_insteadOfOverflowingTheOffset() throws Exception {
        UserAccount ana = testData.createUser();
        // 107374183 * 20 = 2147483660 > Integer.MAX_VALUE
        titles(ana, "page", "107374183", "size", "20")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").value(empty()));
        // the largest page number Spring accepts
        titles(ana, "page", "2147483647", "size", "50")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").value(empty()));
    }

    @Test
    void combinedFilters_narrowTheResult_andStayPaginated() throws Exception {
        UserAccount ana = testData.createUser();
        String city = testData.uniqueName("Vigo");
        create(ana, ev("trail-corto", city, 0, Map.of("type", "TRAINING", "distanceKm", 8.5)));
        create(ana, ev("trail-medio", city, 1, Map.of("type", "TRAINING", "distanceKm", 15)));
        create(ana, ev("trail-largo", city, 2, Map.of("type", "RACE", "distanceKm", 42)));
        create(ana, ev("sin-distancia", city, 3, Map.of("type", "MEETUP")));
        create(ana, ev("otra-ciudad", "Lugo", 0, Map.of("type", "TRAINING")));
        // Published before T57b, without distance (it is required to publish since then)
        jdbcTemplate.update("UPDATE events SET distance_km = NULL WHERE title = ?", t(city, "sin-distancia"));

        // city, case-insensitive, soonest first
        titles(ana, "city", city.toUpperCase()).andExpect(jsonPath("$.content[*].title")
                .value(contains(t(city, "trail-corto"), t(city, "trail-medio"), t(city, "trail-largo"), t(city, "sin-distancia"))));
        // type
        titles(ana, "city", city, "type", "RACE")
                .andExpect(jsonPath("$.content[*].title").value(contains(t(city, "trail-largo"))));
        // distance range (events without distance never match a distance filter)
        titles(ana, "city", city, "minDistance", "10", "maxDistance", "42")
                .andExpect(jsonPath("$.content[*].title").value(contains(t(city, "trail-medio"), t(city, "trail-largo"))));
        titles(ana, "city", city, "maxDistance", "8.5")
                .andExpect(jsonPath("$.content[*].title").value(contains(t(city, "trail-corto"))));
        // from / to
        titles(ana, "city", city, "from", BASE.plus(1, ChronoUnit.DAYS).toString(), "to", BASE.plus(2, ChronoUnit.DAYS).toString())
                .andExpect(jsonPath("$.content[*].title").value(contains(t(city, "trail-medio"), t(city, "trail-largo"))));
        // pagination
        titles(ana, "city", city, "size", "3", "page", "1")
                .andExpect(jsonPath("$.content[*].title").value(contains(t(city, "sin-distancia"))))
                .andExpect(jsonPath("$.totalElements").value(4));
        // no match
        titles(ana, "city", city, "type", "EVENT").andExpect(jsonPath("$.content").value(empty()));
    }

    @Test
    void blockedUsersInEitherDirection_areHiddenFromTheGeneralAndCommunityListings() throws Exception {
        UserAccount me = testData.createUser();
        UserAccount blockedByMe = testData.createUser();
        UserAccount blockingMe = testData.createUser();
        UserAccount other = testData.createUser();
        Community community = testData.createCommunity(other);
        Community ofBlockedByMe = testData.createCommunity(blockedByMe);
        Community ofBlockingMe = testData.createCommunity(blockingMe);
        String city = testData.uniqueName("Bloqueos");
        create(other, ev("de-otra", city, 0, Map.of()));
        create(blockedByMe, ev("bloqueada-por-mi", city, 1, Map.of()));
        create(blockingMe, ev("me-bloquea", city, 2, Map.of()));
        create(me, ev("mia", city, 3, Map.of()));
        create(other, ev("com-otra", city, 4, Map.of("communityId", community.getPublicId())));
        create(blockedByMe, ev("com-bloqueada", city, 5, Map.of("communityId", ofBlockedByMe.getPublicId())));
        create(blockingMe, ev("com-me-bloquea", city, 6, Map.of("communityId", ofBlockingMe.getPublicId())));
        blocks.block(me.getId(), blockedByMe.getUsername());
        blocks.block(blockingMe.getId(), me.getUsername());

        titles(me, "city", city).andExpect(jsonPath("$.content[*].title")
                .value(contains(t(city, "de-otra"), t(city, "mia"), t(city, "com-otra"))))
                .andExpect(jsonPath("$.totalElements").value(3));
        mockMvc.perform(get("/api/communities/" + community.getSlug() + "/events").with(auth.bearer(me)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].title").value(contains(t(city, "com-otra"))));
        for (Community hidden : new Community[] { ofBlockedByMe, ofBlockingMe }) {
            mockMvc.perform(get("/api/communities/" + hidden.getSlug() + "/events").with(auth.bearer(me)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content").value(empty()));
        }
    }

    @Test
    void boundingBox_returnsOnlyEventsInsideIt() throws Exception {
        UserAccount ana = testData.createUser();
        String tag = testData.uniqueName("bbox");
        create(ana, ev("dentro", tag, 0, Map.of("latitude", 42.2, "longitude", -8.7)));
        create(ana, ev("fuera", tag, 1, Map.of("latitude", 40.4, "longitude", -3.7)));
        create(ana, ev("sin-coordenadas", tag, 2, Map.of()));
        // Published before T57b, without a point (it is required to publish since then)
        jdbcTemplate.update("UPDATE events SET latitude = NULL, longitude = NULL WHERE title = ?", t(tag, "sin-coordenadas"));

        mockMvc.perform(get("/api/events").with(auth.bearer(ana)).param("city", tag)
                        .param("minLat", "42").param("maxLat", "43").param("minLng", "-9").param("maxLng", "-8"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].title").value(contains(t(tag, "dentro"))))
                .andExpect(jsonPath("$.content[0].latitude").value(42.2))
                .andExpect(jsonPath("$.content[0].longitude").value(-8.7));
        // Events without a meeting point come back with null coordinates (BUG-062)
        mockMvc.perform(get("/api/events").with(auth.bearer(ana)).param("city", tag))
                .andExpect(jsonPath("$.content[?(@.title=='" + t(tag, "sin-coordenadas") + "')].latitude").value(contains((Object) null)));
        // The bounding box alone (no city): a box around Madrid finds the Madrid event
        mockMvc.perform(get("/api/events").with(auth.bearer(ana))
                        .param("size", "50").param("minLat", "40.3").param("maxLat", "40.5").param("minLng", "-3.8").param("maxLng", "-3.6"))
                .andExpect(jsonPath("$.content[*].title").value(org.hamcrest.Matchers.hasItem(t(tag, "fuera"))));

        // incomplete or inverted boxes are rejected
        mockMvc.perform(get("/api/events").with(auth.bearer(ana)).param("minLat", "42")).andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/events").with(auth.bearer(ana))
                        .param("minLat", "43").param("maxLat", "42").param("minLng", "-9").param("maxLng", "-8"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void organizerMe_andAttendingMe_areRelativeToTheCaller() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        String city = testData.uniqueName("Ourense");
        create(ana, ev("de-ana", city, 0, Map.of()));
        UUID beas = idOf(create(bea, ev("de-bea", city, 1, Map.of())));
        UUID full = idOf(create(bea, ev("completo", city, 2, Map.of("capacity", 1))));
        UUID cancelled = idOf(create(bea, ev("cancelado", city, 3, Map.of())));
        act(bea, "/api/events/" + cancelled + "/cancel");
        act(ana, "/api/events/" + beas + "/join");
        act(ana, "/api/events/" + full + "/join"); // waitlist

        titles(ana, "city", city, "organizer", "me")
                .andExpect(jsonPath("$.content[*].title").value(contains(t(city, "de-ana"))));
        titles(ana, "city", city, "attending", "me") // GOING and WAITLIST, not cancelled events
                .andExpect(jsonPath("$.content[*].title").value(contains(t(city, "de-ana"), t(city, "de-bea"), t(city, "completo"))));
        titles(bea, "city", city, "organizer", "me", "attending", "me")
                .andExpect(jsonPath("$.content[*].title").value(contains(t(city, "de-bea"), t(city, "completo"))));
        titles(ana, "city", city, "organizer", "someone-else").andExpect(status().isBadRequest());
        // she leaves: no longer attending
        act(ana, "/api/events/" + beas + "/leave");
        titles(ana, "city", city, "attending", "me")
                .andExpect(jsonPath("$.content[*].title").value(contains(t(city, "de-ana"), t(city, "completo"))));
    }

    @Test
    void communityEvents_respectVisibility_inEveryListing() throws Exception {
        UserAccount owner = testData.createUser();
        UserAccount member = testData.createUser();
        UserAccount outsider = testData.createUser();
        UserAccount banned = testData.createUser();
        Community community = testData.createCommunity(owner);
        Community other = testData.createCommunity(owner);
        communityService.joinCommunity(community.getPublicId(), member);
        communityService.joinCommunity(community.getPublicId(), banned);
        jdbcTemplate.update("UPDATE community_members SET status = 'BANNED' WHERE user_account_id = ?", banned.getId());

        String city = testData.uniqueName("Pontevedra");
        create(owner, ev("publico", city, 0, Map.of("communityId", community.getPublicId())));
        create(owner, ev("privado", city, 1, Map.of("communityId", community.getPublicId(), "visibility", "COMMUNITY")));
        create(owner, ev("de-la-otra", city, 2, Map.of("communityId", other.getPublicId())));
        create(owner, ev("sin-comunidad", city, 3, Map.of()));

        String url = "/api/communities/" + community.getSlug() + "/events";
        mockMvc.perform(get(url).with(auth.bearer(member)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].title").value(contains(t(city, "publico"), t(city, "privado"))));
        mockMvc.perform(get(url).with(auth.bearer(owner)))
                .andExpect(jsonPath("$.content[*].title").value(contains(t(city, "publico"), t(city, "privado"))));
        mockMvc.perform(get(url).with(auth.bearer(outsider)))
                .andExpect(jsonPath("$.content[*].title").value(contains(t(city, "publico"))));
        // Expelled, not even the public ones (BUG-160, D-078)
        mockMvc.perform(get(url).with(auth.bearer(banned)))
                .andExpect(jsonPath("$.content").value(empty()));
        mockMvc.perform(get(url).param("type", "EVENT").with(auth.bearer(member)))
                .andExpect(jsonPath("$.content").value(empty()));
        mockMvc.perform(get("/api/communities/no-such-community/events").with(auth.bearer(member)))
                .andExpect(status().isNotFound());

        // The COMMUNITY event never leaks through any filter of the general listing either
        titles(outsider, "city", city).andExpect(jsonPath("$.content[*].title")
                .value(containsInAnyOrder(t(city, "publico"), t(city, "de-la-otra"), t(city, "sin-comunidad"))));
        titles(outsider, "city", city, "communityId", community.getPublicId().toString())
                .andExpect(jsonPath("$.content[*].title").value(contains(t(city, "publico"))));
        titles(member, "city", city, "communityId", community.getPublicId().toString())
                .andExpect(jsonPath("$.content[*].title").value(contains(t(city, "publico"), t(city, "privado"))));
    }

    @Test
    void invalidFilters_areRejected() throws Exception {
        UserAccount ana = testData.createUser();
        titles(ana, "type", "PICNIC").andExpect(status().isBadRequest());
        titles(ana, "from", "yesterday").andExpect(status().isBadRequest());
        titles(ana, "from", BASE.toString(), "to", BASE.minus(1, ChronoUnit.DAYS).toString()).andExpect(status().isBadRequest());
        titles(ana, "minDistance", "20", "maxDistance", "10").andExpect(status().isBadRequest());
    }

    @Test
    void q_matchesTitleCityAndPlace_ignoringCaseAndAccents_andComposesWithOtherFilters() throws Exception {
        UserAccount ana = testData.createUser();
        String tag = testData.uniqueName("qtag").toLowerCase();
        create(ana, ev("Ruta de A Coruña " + tag, "Santiago", 0, Map.of("type", "TRAINING")));
        create(ana, ev("Café y charla " + tag, "Santiago", 1, Map.of("type", "MEETUP")));
        create(ana, ev("Al 100% " + tag, "Santiago", 2, Map.of("type", "MEETUP")));
        create(ana, ev("Al 100x " + tag, "Santiago", 3, Map.of("type", "MEETUP")));
        create(ana, ev("snake_case " + tag, "Santiago", 4, Map.of("type", "MEETUP")));
        create(ana, ev("snakeXcase " + tag, "Santiago", 5, Map.of("type", "MEETUP")));
        create(ana, ev("lugar " + tag, "Ourense", 6, Map.of("meetingPointName", "Praza do Ferro")));

        String coruna = "Ruta de A Coruña " + tag + " Santiago";
        titles(ana, "q", "CORUNA " + tag).andExpect(jsonPath("$.content[*].title").value(contains(coruna)));
        titles(ana, "q", "coruña " + tag).andExpect(jsonPath("$.content[*].title").value(contains(coruna)));
        titles(ana, "q", "cafe y").andExpect(jsonPath("$.content[?(@.title=='Café y charla " + tag + " Santiago')]").isNotEmpty());
        // city and meeting point are searched too
        titles(ana, "q", "ferro").andExpect(jsonPath("$.content[?(@.city=='Ourense')]").isNotEmpty());
        titles(ana, "q", "ourense", "size", "50").andExpect(jsonPath("$.content[?(@.city=='Ourense')]").isNotEmpty());
        // % and _ are literal
        titles(ana, "q", "100% " + tag).andExpect(jsonPath("$.content[*].title").value(contains("Al 100% " + tag + " Santiago")));
        titles(ana, "q", "snake_case " + tag).andExpect(jsonPath("$.content[*].title").value(contains("snake_case " + tag + " Santiago")));
        // with other filters and pagination
        titles(ana, "q", tag, "type", "TRAINING").andExpect(jsonPath("$.content[*].title").value(contains(coruna)));
        titles(ana, "q", tag, "size", "2", "page", "1").andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.totalElements").value(7));
        // blank is the same as none
        titles(ana, "q", "  ").andExpect(status().isOk());
    }

    @Test
    void q_rejectsTooShortOrTooLongText() throws Exception {
        UserAccount ana = testData.createUser();
        titles(ana, "q", "a").andExpect(status().isBadRequest());
        titles(ana, "q", " a ").andExpect(status().isBadRequest());
        titles(ana, "q", "x".repeat(81)).andExpect(status().isBadRequest());
        titles(ana, "q", "x".repeat(80)).andExpect(status().isOk());
    }

    @Test
    void startedButNotFinishedEvents_stayListedAsInProgress_untilTheirEnd() throws Exception {
        UserAccount ana = testData.createUser();
        String city = testData.uniqueName("EnCurso");
        UUID tripId = idOf(create(ana, ev("excursion", city, 1, Map.of("type", "EVENT"))));        // started, ends tomorrow
        UUID noEndId = idOf(create(ana, ev("sin-fin", city, 1, Map.of())));                         // started 2 h ago, default 3 h (BUG-194)
        UUID overEndId = idOf(create(ana, ev("acabada-con-fin", city, 1, Map.of())));              // ended 1 h ago
        UUID overDefaultId = idOf(create(ana, ev("acabada-sin-fin", city, 1, Map.of())));          // started 4 h ago, no end
        UUID futureId = idOf(create(ana, ev("futura", city, 1, Map.of())));
        jdbcTemplate.update("UPDATE events SET starts_at = now() - interval '1 day', ends_at = now() + interval '1 day' WHERE public_id = ?", tripId);
        jdbcTemplate.update("UPDATE events SET starts_at = now() - interval '2 hours' WHERE public_id = ?", noEndId);
        jdbcTemplate.update("UPDATE events SET starts_at = now() - interval '5 hours', ends_at = now() - interval '1 hour' WHERE public_id = ?", overEndId);
        jdbcTemplate.update("UPDATE events SET starts_at = now() - interval '4 hours' WHERE public_id = ?", overDefaultId);

        titles(ana, "city", city).andExpect(jsonPath("$.content[*].title")
                .value(contains(t(city, "excursion"), t(city, "sin-fin"), t(city, "futura"))))
                .andExpect(jsonPath("$.content[0].inProgress").value(true))
                .andExpect(jsonPath("$.content[1].inProgress").value(true))
                .andExpect(jsonPath("$.content[2].inProgress").value(false))
                .andExpect(jsonPath("$.content[*].finished").value(contains(false, false, false)))
                .andExpect(jsonPath("$.totalElements").value(3));
        // Mis quedadas and the organizer's own listing
        titles(ana, "city", city, "organizer", "me").andExpect(jsonPath("$.totalElements").value(3));
        mockMvc.perform(get("/api/events").param("attending", "me").param("city", city).with(auth.bearer(ana)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(3));
        // the detail agrees with the listing
        mockMvc.perform(get("/api/events/" + tripId).with(auth.bearer(ana)))
                .andExpect(jsonPath("$.status").value("SCHEDULED")).andExpect(jsonPath("$.inProgress").value(true));
        mockMvc.perform(get("/api/events/" + futureId).with(auth.bearer(ana)))
                .andExpect(jsonPath("$.inProgress").value(false));
        mockMvc.perform(get("/api/events/" + overDefaultId).with(auth.bearer(ana)))
                .andExpect(jsonPath("$.status").value("FINISHED")).andExpect(jsonPath("$.inProgress").value(false));
    }

    @Test
    void mine_includesRecentPastEvents_whenFromReachesBack_andNothingFromOthers() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        String city = testData.uniqueName("Anteriores");
        UUID organized = idOf(create(ana, ev("organizada", city, 1, Map.of())));
        UUID went = idOf(create(bea, ev("fui", city, 1, Map.of())));
        UUID notHers = idOf(create(bea, ev("ajena", city, 1, Map.of())));
        UUID upcoming = idOf(create(bea, ev("proxima", city, 1, Map.of())));
        act(ana, "/api/events/" + went + "/join");
        act(ana, "/api/events/" + upcoming + "/join");
        jdbcTemplate.update("UPDATE events SET starts_at = now() - interval '3 days' WHERE public_id IN (?, ?, ?)", organized, went, notHers);

        String from = Instant.now().minus(30, ChronoUnit.DAYS).toString();
        String to = Instant.now().toString();
        // default: only what is not over
        titles(ana, "city", city, "attending", "me").andExpect(jsonPath("$.content[*].title").value(contains(t(city, "proxima"))));
        // reaching back: the ones she organized or went to, not somebody else's
        titles(ana, "city", city, "attending", "me", "from", from, "to", to)
                .andExpect(jsonPath("$.content[*].title").value(contains(t(city, "organizada"), t(city, "fui"))))
                .andExpect(jsonPath("$.content[*].inProgress").value(contains(false, false)))
                .andExpect(jsonPath("$.content[*].finished").value(contains(true, true)));
        // she does not see what she has no part in, even reaching back
        titles(ana, "city", city, "attending", "me", "from", from)
                .andExpect(jsonPath("$.content[*].title").value(not(hasItem(t(city, "ajena")))));
    }

    // Title unique per tag, so tests do not see each other's events
    private static String t(String tag, String name) {
        return name + " " + tag;
    }

    private Map<String, Object> ev(String name, String city, int dayOffset, Map<String, Object> extra) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("title", t(city, name));
        body.put("type", "MEETUP");
        body.put("timezone", "Europe/Madrid");
        body.put("startsAt", BASE.plus(dayOffset, ChronoUnit.DAYS).toString());
        body.put("meetingPointName", "Punto de encuentro");
        body.put("city", city);
        body.putAll(extra);
        return body;
    }

    private ResultActions create(UserAccount user, Map<String, Object> body) throws Exception {
        return mockMvc.perform(post("/api/events").with(auth.bearer(user))
                .contentType(MediaType.APPLICATION_JSON).content(json(io.github.yagogefaell.asaltamontes.support.TestDataFactory.publishable(body))))
                .andExpect(status().isCreated());
    }

    private void act(UserAccount user, String url) throws Exception {
        mockMvc.perform(post(url).with(auth.bearer(user))).andExpect(status().isOk());
    }

    private ResultActions titles(UserAccount user, String... params) throws Exception {
        var request = get("/api/events").with(auth.bearer(user));
        for (int i = 0; i < params.length; i += 2) {
            request.param(params[i], params[i + 1]);
        }
        return mockMvc.perform(request);
    }

    private UUID idOf(ResultActions result) throws Exception {
        return UUID.fromString(objectMapper.readTree(result.andReturn().getResponse().getContentAsString()).get("id").asText());
    }
}
