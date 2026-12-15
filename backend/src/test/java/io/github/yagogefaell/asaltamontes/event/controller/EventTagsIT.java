package io.github.yagogefaell.asaltamontes.event.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;

import com.fasterxml.jackson.databind.JsonNode;

import io.github.yagogefaell.asaltamontes.community.domain.Community;
import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.support.TestDataFactory;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;

/**
 * T84 (D-066.6): the closed list of tags (seed, panel), the tags of an event (create, edit, series, card and detail) and
 * the new filters of GET /api/events. Every test uses its own city and, when it changes the list, its own tags, so the
 * seed stays as it is for the rest.
 */
class EventTagsIT extends AbstractIntegrationTest {

    @Autowired private JdbcTemplate jdbc;

    private static final ZoneId MADRID = ZoneId.of("Europe/Madrid");
    private static final LocalDate DAY = LocalDate.now(MADRID).plusDays(10);

    // ---------------------------------------------------------------- the list

    @Test
    void theSeedOfD0666_isListedInTheOrderOfTheChips() throws Exception {
        mockMvc.perform(get("/api/event-tags").with(auth.bearer(testData.createUser())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].slug").value("principiantes"))
                .andExpect(jsonPath("$[0].name").value("Principiantes"))
                .andExpect(jsonPath("$[*].slug").value(hasItem("trail-tecnico")))
                .andExpect(jsonPath("$[*].name").value(hasItem("Con café")))
                .andExpect(jsonPath("$[*].slug").value(hasItem("fin-de-semana")));
    }

    // ---------------------------------------------------------------- tags of an event

    @Test
    void anEventTakesUpToThreeActiveTags_andShowsThemInTheDetailAndTheCard() throws Exception {
        UserAccount ana = testData.createUser();
        String city = testData.uniqueName("Etiquetas");

        UUID id = idOf(create(ana, ev("cafe", city, LocalTime.of(9, 0), Map.of("tags", List.of("con-cafe", "cuestas", "Con-Cafe "))))
                .andExpect(status().isCreated())
                // Repeated ones count once; the order is the one of the list
                .andExpect(jsonPath("$.tags[*].slug").value(contains("cuestas", "con-cafe")))
                .andExpect(jsonPath("$.tags[1].name").value("Con café")));

        mockMvc.perform(get("/api/events/" + id).with(auth.bearer(ana)))
                .andExpect(jsonPath("$.tags[*].slug").value(contains("cuestas", "con-cafe")));
        titles(ana, "city", city)
                .andExpect(jsonPath("$.content[0].tags[*].slug").value(contains("cuestas", "con-cafe")))
                .andExpect(jsonPath("$.content[0].tags[1].name").value("Con café"));

        // More than 3, unknown ones: 400
        create(ana, ev("cuatro", city, LocalTime.of(9, 0),
                Map.of("tags", List.of("con-cafe", "cuestas", "largas", "intervalos")))).andExpect(status().isBadRequest());
        create(ana, ev("inventada", city, LocalTime.of(9, 0), Map.of("tags", List.of("inventada"))))
                .andExpect(status().isBadRequest());
        // Without tags: an empty list
        create(ana, ev("sin", city, LocalTime.of(9, 0), Map.of())).andExpect(jsonPath("$.tags").value(empty()));
    }

    @Test
    void editingReplacesTheTags_andAnEmptyListClearsThem() throws Exception {
        UserAccount ana = testData.createUser();
        String city = testData.uniqueName("Editar");
        UUID id = idOf(create(ana, ev("editar", city, LocalTime.of(9, 0), Map.of("tags", List.of("largas")))));

        edit(ana, id, Map.of("title", "Otro título"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tags[*].slug").value(contains("largas")));
        edit(ana, id, Map.of("tags", List.of("intervalos", "de-noche")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tags[*].slug").value(contains("intervalos", "de-noche")));
        edit(ana, id, Map.of("tags", List.of("a", "b", "c", "d"))).andExpect(status().isBadRequest());
        edit(ana, id, Map.of("tags", List.of())).andExpect(status().isOk()).andExpect(jsonPath("$.tags").value(empty()));
        Map<String, Object> cleared = new HashMap<>();
        cleared.put("tags", null);
        edit(ana, id, cleared).andExpect(status().isOk()).andExpect(jsonPath("$.tags").value(empty()));
    }

    @Test
    void theOccurrencesOfASeries_takeItsTags_andAnEditOfTheSeriesChangesThem() throws Exception {
        UserAccount ana = testData.createUser();
        Map<String, Object> body = ev("serie", testData.uniqueName("Serie"), LocalTime.of(19, 0),
                Map.of("tags", List.of("intervalos"), "repeat", Map.of("frequency", "WEEKLY")));
        UUID first = idOf(create(ana, body).andExpect(status().isCreated()));
        Long seriesId = jdbc.queryForObject("SELECT series_id FROM events WHERE public_id = ?", Long.class, first);
        assertThat(tagsOfSeries(seriesId)).isNotEmpty().allMatch("intervalos"::equals);

        mockMvc.perform(patch("/api/events/" + first + "/series").with(auth.bearer(ana))
                        .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("tags", List.of("cuestas")))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tags[*].slug").value(contains("cuestas")));
        assertThat(tagsOfSeries(seriesId)).isNotEmpty().allMatch("cuestas"::equals);
        mockMvc.perform(patch("/api/events/" + first + "/series").with(auth.bearer(ana))
                        .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("tags", List.of("inventada")))))
                .andExpect(status().isBadRequest());
    }

    // ---------------------------------------------------------------- panel

    @Test
    void onlyAnAdminKeepsTheList_andADeactivatedTagIsNeitherChosenNorShownNorFiltered() throws Exception {
        UserAccount admin = staff("ADMIN");
        UserAccount ana = testData.createUser();
        String name = testData.uniqueName("Con perro");
        for (UserAccount who : new UserAccount[] {ana, staff("MODERATOR")}) {
            mockMvc.perform(get("/api/admin/event-tags").with(auth.bearer(who))).andExpect(status().isForbidden());
            mockMvc.perform(post("/api/admin/event-tags").with(auth.bearer(who)).contentType(MediaType.APPLICATION_JSON)
                    .content(json(Map.of("name", name)))).andExpect(status().isForbidden());
        }

        JsonNode created = body(mockMvc.perform(post("/api/admin/event-tags").with(auth.bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("name", name))))
                .andExpect(status().isCreated()));
        String slug = created.get("slug").asText();
        assertThat(slug).startsWith("con-perro");
        assertThat(created.get("active").asBoolean()).isTrue();
        assertThat(created.get("eventCount").asLong()).isZero();
        // Same name in other case: 409; blank: 400
        mockMvc.perform(post("/api/admin/event-tags").with(auth.bearer(admin)).contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("name", name.toUpperCase())))).andExpect(status().isConflict());
        mockMvc.perform(post("/api/admin/event-tags").with(auth.bearer(admin)).contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("name", "  ")))).andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/event-tags").with(auth.bearer(ana))).andExpect(jsonPath("$[*].slug").value(hasItem(slug)));

        // Chosen and filtered by while active
        String city = testData.uniqueName("Perros");
        UUID id = idOf(create(ana, ev("perro", city, LocalTime.of(9, 0), Map.of("tags", List.of(slug, "largas")))));
        titles(ana, "city", city, "tag", slug).andExpect(jsonPath("$.content[*].title").value(contains(t(city, "perro"))));

        // Renamed: the slug stays
        String renamed = testData.uniqueName("Con perrito");
        mockMvc.perform(put("/api/admin/event-tags/" + slug).with(auth.bearer(admin)).contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", renamed))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.slug").value(slug))
                .andExpect(jsonPath("$.name").value(renamed))
                .andExpect(jsonPath("$.eventCount").value(1));
        mockMvc.perform(get("/api/events/" + id).with(auth.bearer(ana))).andExpect(jsonPath("$.tags[*].name").value(hasItem(renamed)));

        // Deactivated: out of the list, of the event, of the filter, and it cannot be chosen
        mockMvc.perform(put("/api/admin/event-tags/" + slug).with(auth.bearer(admin)).contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", renamed, "active", false))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));
        mockMvc.perform(get("/api/event-tags").with(auth.bearer(ana))).andExpect(jsonPath("$[*].slug").value(not(hasItem(slug))));
        mockMvc.perform(get("/api/events/" + id).with(auth.bearer(ana))).andExpect(jsonPath("$.tags[*].slug").value(contains("largas")));
        titles(ana, "city", city).andExpect(jsonPath("$.content[0].tags[*].slug").value(contains("largas")));
        titles(ana, "city", city, "tag", slug).andExpect(jsonPath("$.content").value(empty()));
        create(ana, ev("otra", city, LocalTime.of(9, 0), Map.of("tags", List.of(slug)))).andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/admin/event-tags").with(auth.bearer(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.slug == '" + slug + "')].active").value(contains(false)));
        mockMvc.perform(put("/api/admin/event-tags/no-existe").with(auth.bearer(admin)).contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("name", testData.uniqueName("Nada"))))).andExpect(status().isNotFound());
    }

    // ---------------------------------------------------------------- filters

    @Test
    void levelTerrainAndTag_filter_andCombine() throws Exception {
        UserAccount ana = testData.createUser();
        String city = testData.uniqueName("Niveles");
        create(ana, ev("principiante-trail", city, LocalTime.of(8, 0),
                Map.of("level", "BEGINNER", "terrain", "TRAIL", "tags", List.of("principiantes"))));
        create(ana, ev("todas-asfalto", city, LocalTime.of(9, 0), Map.of("level", "ALL", "terrain", "ROAD")));
        create(ana, ev("avanzada-trail", city, LocalTime.of(10, 0),
                Map.of("level", "ADVANCED", "terrain", "TRAIL", "tags", List.of("trail-tecnico"))));
        create(ana, ev("sin-nivel", city, LocalTime.of(11, 0), Map.of("terrain", "MIXED")));
        // Published before T57a, without level
        jdbc.update("UPDATE events SET level = NULL WHERE title = ?", t(city, "sin-nivel"));

        // A level takes the ones for every level (ALL or none)
        titles(ana, "city", city, "level", "BEGINNER").andExpect(jsonPath("$.content[*].title")
                .value(contains(t(city, "principiante-trail"), t(city, "todas-asfalto"), t(city, "sin-nivel"))));
        titles(ana, "city", city, "level", "ALL").andExpect(jsonPath("$.content[*].title")
                .value(contains(t(city, "todas-asfalto"), t(city, "sin-nivel"))));
        titles(ana, "city", city, "terrain", "TRAIL").andExpect(jsonPath("$.content[*].title")
                .value(contains(t(city, "principiante-trail"), t(city, "avanzada-trail"))));
        titles(ana, "city", city, "tag", "TRAIL-TECNICO").andExpect(jsonPath("$.content[*].title")
                .value(contains(t(city, "avanzada-trail"))));
        // Combined
        titles(ana, "city", city, "level", "ADVANCED", "terrain", "TRAIL").andExpect(jsonPath("$.content[*].title")
                .value(contains(t(city, "avanzada-trail"))));
        titles(ana, "city", city, "level", "BEGINNER", "terrain", "TRAIL", "tag", "principiantes")
                .andExpect(jsonPath("$.totalElements").value(1));
        titles(ana, "city", city, "level", "BEGINNER", "tag", "trail-tecnico").andExpect(jsonPath("$.content").value(empty()));
        titles(ana, "city", city, "tag", "no-existe").andExpect(jsonPath("$.content").value(empty()));
        // Not a level: 400
        titles(ana, "city", city, "level", "EXPERT").andExpect(status().isBadRequest());
    }

    @Test
    void anEventWithoutPace_comesOutWithAnyPace_andARangeTakesTheOnesInside() throws Exception {
        UserAccount ana = testData.createUser();
        String city = testData.uniqueName("Ritmos");
        create(ana, ev("sin-ritmo", city, LocalTime.of(8, 0), Map.of()));
        create(ana, ev("rapida", city, LocalTime.of(9, 0), Map.of("paceMinSPerKm", 270, "paceMaxSPerKm", 300)));
        create(ana, ev("tranquila", city, LocalTime.of(10, 0), Map.of("paceMinSPerKm", 360, "paceMaxSPerKm", 420)));
        create(ana, ev("hasta-6", city, LocalTime.of(11, 0), Map.of("paceMaxSPerKm", 360)));

        titles(ana, "city", city, "pace", "300").andExpect(jsonPath("$.content[*].title")
                .value(contains(t(city, "sin-ritmo"), t(city, "rapida"), t(city, "hasta-6"))));
        titles(ana, "city", city, "pace", "400").andExpect(jsonPath("$.content[*].title")
                .value(contains(t(city, "sin-ritmo"), t(city, "tranquila"))));
        titles(ana, "city", city, "pace", "600").andExpect(jsonPath("$.content[*].title")
                .value(contains(t(city, "sin-ritmo"))));
        titles(ana, "city", city, "pace", "60").andExpect(status().isBadRequest());
    }

    @Test
    void timeOfDay_isTheHourOfTheStart_inTheTimeZoneOfTheEvent() throws Exception {
        UserAccount ana = testData.createUser();
        String city = testData.uniqueName("Horario");
        create(ana, ev("madrugada", city, LocalTime.of(6, 30), Map.of()));
        create(ana, ev("mediodia", city, LocalTime.of(13, 59), Map.of()));
        create(ana, ev("tarde", city, LocalTime.of(18, 0), Map.of()));
        create(ana, ev("noche", city, LocalTime.of(21, 0), Map.of()));
        // 13:30 in Madeira is 14:30 in Madrid: still the morning, local to the event
        Map<String, Object> madeira = ev("madeira", city, LocalTime.of(8, 0), Map.of());
        madeira.put("timezone", "Atlantic/Madeira");
        madeira.put("startsAt", DAY.atTime(13, 30).atZone(ZoneId.of("Atlantic/Madeira")).toInstant().toString());
        create(ana, madeira);

        titles(ana, "city", city, "timeOfDay", "MORNING").andExpect(jsonPath("$.content[*].title")
                .value(containsInAnyOrder(t(city, "madrugada"), t(city, "mediodia"), t(city, "madeira"))));
        titles(ana, "city", city, "timeOfDay", "AFTERNOON").andExpect(jsonPath("$.content[*].title")
                .value(contains(t(city, "tarde"))));
        titles(ana, "city", city, "timeOfDay", "EVENING").andExpect(jsonPath("$.content[*].title")
                .value(contains(t(city, "noche"))));
        titles(ana, "city", city, "timeOfDay", "NIGHT").andExpect(status().isBadRequest());
    }

    @Test
    void theFilters_respectTheVisibility() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        Community community = testData.createCommunity(ana);
        String city = testData.uniqueName("Visibles");
        create(ana, ev("publica", city, LocalTime.of(8, 0), Map.of("level", "BEGINNER", "tags", List.of("con-cafe"))));
        create(ana, ev("de-miembros", city, LocalTime.of(9, 0), Map.of("level", "BEGINNER", "tags", List.of("con-cafe"),
                "communityId", community.getPublicId(), "visibility", "COMMUNITY")));

        titles(ana, "city", city, "level", "BEGINNER", "tag", "con-cafe", "timeOfDay", "MORNING", "pace", "330")
                .andExpect(jsonPath("$.content[*].title").value(contains(t(city, "publica"), t(city, "de-miembros"))));
        titles(bea, "city", city, "level", "BEGINNER", "tag", "con-cafe", "timeOfDay", "MORNING", "pace", "330")
                .andExpect(jsonPath("$.content[*].title").value(contains(t(city, "publica"))))
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    // ---------------------------------------------------------------- helpers

    private List<String> tagsOfSeries(Long seriesId) {
        return jdbc.queryForList("""
                SELECT t.slug FROM event_tags et JOIN tags t ON t.id = et.tag_id JOIN events e ON e.id = et.event_id
                WHERE e.series_id = ?
                """, String.class, seriesId);
    }

    private static String t(String tag, String name) {
        return name + " " + tag;
    }

    private Map<String, Object> ev(String name, String city, LocalTime at, Map<String, Object> extra) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("title", t(city, name));
        body.put("type", "MEETUP");
        body.put("timezone", "Europe/Madrid");
        body.put("startsAt", DAY.atTime(at).atZone(MADRID).toInstant().toString());
        body.put("meetingPointName", "Punto de encuentro");
        body.put("city", city);
        body.putAll(extra);
        return body;
    }

    private ResultActions create(UserAccount user, Map<String, Object> body) throws Exception {
        return mockMvc.perform(post("/api/events").with(auth.bearer(user))
                .contentType(MediaType.APPLICATION_JSON).content(json(TestDataFactory.publishable(body))));
    }

    private ResultActions edit(UserAccount user, UUID id, Map<String, Object> body) throws Exception {
        return mockMvc.perform(patch("/api/events/" + id).with(auth.bearer(user))
                .contentType(MediaType.APPLICATION_JSON).content(json(body)));
    }

    private ResultActions titles(UserAccount user, String... params) throws Exception {
        var request = get("/api/events").with(auth.bearer(user));
        for (int i = 0; i < params.length; i += 2) {
            request.param(params[i], params[i + 1]);
        }
        return mockMvc.perform(request);
    }

    private JsonNode body(ResultActions result) throws Exception {
        return objectMapper.readTree(result.andReturn().getResponse().getContentAsString());
    }

    private UUID idOf(ResultActions result) throws Exception {
        return UUID.fromString(body(result).get("id").asText());
    }

    private UserAccount staff(String role) {
        UserAccount user = testData.createUser();
        jdbc.update("UPDATE users SET role = ? WHERE id = ?", role, user.getId());
        return user;
    }
}
