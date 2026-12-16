package io.github.yagogefaell.asaltamontes.event.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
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
import io.github.yagogefaell.asaltamontes.community.service.CommunityModerationService;
import io.github.yagogefaell.asaltamontes.community.service.CommunityService;
import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;

/** T57a: level, terrain, pace, «nadie se queda atrás», duration, links, the EVENT type and who may sign as the community. */
class EventFieldsIT extends AbstractIntegrationTest {

    @Autowired private CommunityService communityService;
    @Autowired private CommunityModerationService moderationService;
    @Autowired private JdbcTemplate jdbcTemplate;

    private static final Instant NEXT_WEEK = Instant.now().plus(7, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);

    @Test
    void create_storesTheNewFields_andReturnsThemInTheDetailAndTheListing() throws Exception {
        UserAccount ana = testData.createUser();
        String title = testData.uniqueName("Escaleras");
        UUID id = idOf(create(ana, event(title, Map.of(
                "level", "ALL", "terrain", "MIXED", "paceMinSPerKm", 390, "paceMaxSPerKm", 420,
                "noOneLeftBehind", true, "durationMin", 60, "routeUrl", "https://www.komoot.com/tour/1",
                "distanceKm", 5)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.level").value("ALL"))
                .andExpect(jsonPath("$.terrain").value("MIXED"))
                .andExpect(jsonPath("$.paceMinSPerKm").value(390))
                .andExpect(jsonPath("$.paceMaxSPerKm").value(420))
                .andExpect(jsonPath("$.noOneLeftBehind").value(true))
                .andExpect(jsonPath("$.durationMin").value(60))
                .andExpect(jsonPath("$.endsAt").value(NEXT_WEEK.plus(60, ChronoUnit.MINUTES).toString()))
                .andExpect(jsonPath("$.routeUrl").value("https://www.komoot.com/tour/1"))
                .andExpect(jsonPath("$.hostedByCommunity").value(false)));

        mockMvc.perform(get("/api/events").param("q", title).with(auth.bearer(testData.createUser())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(id.toString()))
                .andExpect(jsonPath("$.content[0].level").value("ALL"))
                .andExpect(jsonPath("$.content[0].terrain").value("MIXED"))
                .andExpect(jsonPath("$.content[0].paceMinSPerKm").value(390))
                .andExpect(jsonPath("$.content[0].noOneLeftBehind").value(true))
                .andExpect(jsonPath("$.content[0].hostedByCommunity").value(false));
    }

    @Test
    void anEndAlone_stillWorks_andBecomesTheDuration() throws Exception {
        UserAccount ana = testData.createUser();
        create(ana, event("Con fin", Map.of("endsAt", NEXT_WEEK.plus(90, ChronoUnit.MINUTES).toString())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.durationMin").value(90));
    }

    @Test
    void update_movesTheEndWithTheStart_whenThereIsADuration_andClearsOptionalFields() throws Exception {
        UserAccount ana = testData.createUser();
        // A draft, so the terrain can be cleared (T57b)
        UUID id = idOf(create(ana, event("Rodaje", Map.of("publish", false, "durationMin", 45, "level", "BEGINNER", "terrain", "ROAD",
                "externalUrl", "https://inscripciones.example.org/carrera"))));
        Instant later = NEXT_WEEK.plus(2, ChronoUnit.HOURS);

        Map<String, Object> changes = new LinkedHashMap<>();
        changes.put("startsAt", later.toString());
        changes.put("terrain", null);
        changes.put("externalUrl", null);
        update(ana, id, changes)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.endsAt").value(later.plus(45, ChronoUnit.MINUTES).toString()))
                .andExpect(jsonPath("$.durationMin").value(45))
                .andExpect(jsonPath("$.level").value("BEGINNER"))
                .andExpect(jsonPath("$.terrain").doesNotExist())
                .andExpect(jsonPath("$.externalUrl").doesNotExist());

        update(ana, id, Map.of("durationMin", 120, "noOneLeftBehind", true))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.endsAt").value(later.plus(120, ChronoUnit.MINUTES).toString()))
                .andExpect(jsonPath("$.noOneLeftBehind").value(true));

        Map<String, Object> clearFlag = new LinkedHashMap<>();
        clearFlag.put("noOneLeftBehind", null);
        update(ana, id, clearFlag).andExpect(status().isBadRequest());
    }

    @Test
    void invalidValues_are400() throws Exception {
        UserAccount ana = testData.createUser();
        create(ana, event("Ritmo al revés", Map.of("paceMinSPerKm", 420, "paceMaxSPerKm", 390)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail", containsString("ritmo")));
        create(ana, event("Ritmo imposible", Map.of("paceMinSPerKm", 30))).andExpect(status().isBadRequest());
        create(ana, event("Sin https", Map.of("routeUrl", "http://strava.com/routes/1"))).andExpect(status().isBadRequest());
        create(ana, event("Script", Map.of("externalUrl", "javascript:alert(1)"))).andExpect(status().isBadRequest());
        create(ana, event("Disfrazado", Map.of("routeUrl", "https://www.strava.com@evil.example/route"))).andExpect(status().isBadRequest());
        create(ana, event("Bidi", Map.of("routeUrl", "https://evil.example/\u202Egpj.ruta"))).andExpect(status().isBadRequest());
        create(ana, event("Sin host", Map.of("routeUrl", "https:///ruta"))).andExpect(status().isBadRequest());
        create(ana, event("Duración", Map.of("durationMin", 0))).andExpect(status().isBadRequest());
        create(ana, event("Terreno", Map.of("terrain", "LAVA"))).andExpect(status().isBadRequest());
        create(ana, event("Nivel", Map.of("level", "EXPERT"))).andExpect(status().isBadRequest());
        create(ana, event("Sin comunidad", Map.of("hostedByCommunity", true))).andExpect(status().isBadRequest());

        UUID id = idOf(create(ana, event("Para editar")));
        update(ana, id, Map.of("paceMinSPerKm", 500, "paceMaxSPerKm", 400)).andExpect(status().isBadRequest());
    }

    @Test
    void anExtremeDate_is400_notA500() throws Exception { // BUG-190
        UserAccount ana = testData.createUser();
        String extreme = "+300000-01-01T00:00:00Z";
        create(ana, event("Muy lejos", Map.of("startsAt", extreme))).andExpect(status().isBadRequest());
        create(ana, event("Desborda", Map.of("startsAt", "+999999999-12-31T23:59:59Z", "durationMin", 60)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail", containsString("tres años")));
        create(ana, event("Serie lejana", Map.of("startsAt", "+999999999-12-31T23:59:59Z",
                "repeat", Map.of("frequency", "WEEKLY")))).andExpect(status().isBadRequest());
        create(ana, event("Dentro de cuatro años", Map.of("startsAt", Instant.now().plus(4 * 366, ChronoUnit.DAYS).toString())))
                .andExpect(status().isBadRequest());
        create(ana, event("Dentro de dos años", Map.of("startsAt", Instant.now().plus(2 * 365, ChronoUnit.DAYS).toString())))
                .andExpect(status().isCreated());

        UUID id = idOf(create(ana, event("Para mover", Map.of("durationMin", 60))));
        update(ana, id, Map.of("startsAt", "+999999999-12-31T23:59:59Z")).andExpect(status().isBadRequest());

        Community community = testData.createCommunity(ana);
        for (String path : new String[] {"/api/events", "/api/users/" + ana.getUsername() + "/events",
                "/api/communities/" + community.getSlug() + "/events"}) {
            for (String param : new String[] {"from", "to"}) {
                mockMvc.perform(get(path).param(param, extreme).with(auth.bearer(ana)))
                        .andExpect(status().isBadRequest());
            }
            mockMvc.perform(get(path).param("from", "-200000-01-01T00:00:00Z").with(auth.bearer(ana)))
                    .andExpect(status().isBadRequest());
        }
    }

    @Test
    void anEndMoreThanAWeekAfterTheStart_is400() throws Exception { // BUG-191
        UserAccount ana = testData.createUser();
        create(ana, event("Dos años", Map.of("endsAt", NEXT_WEEK.plus(730, ChronoUnit.DAYS).toString())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail", containsString("una semana")));
        create(ana, event("Una semana justa", Map.of("endsAt", NEXT_WEEK.plus(7, ChronoUnit.DAYS).toString())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.durationMin").value(10080));

        UUID id = idOf(create(ana, event("Para alargar")));
        update(ana, id, Map.of("endsAt", NEXT_WEEK.plus(8, ChronoUnit.DAYS).toString())).andExpect(status().isBadRequest());
        update(ana, id, Map.of("endsAt", NEXT_WEEK.plus(3, ChronoUnit.HOURS).toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.durationMin").value(180));

        // An older event that already lasts longer can still be edited while its dates stay as they are
        jdbcTemplate.update("UPDATE events SET ends_at = starts_at + interval '30 days', duration_min = NULL WHERE public_id = ?", id);
        update(ana, id, Map.of("description", "Sigue editable")).andExpect(status().isOk());
    }

    @Test
    void theOldTripType_isReadAsEvent() throws Exception {
        UserAccount ana = testData.createUser();
        create(ana, event("Excursión", Map.of("type", "TRIP")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.type").value("EVENT"));
    }

    @Test
    void onlyTheStaff_signAsTheCommunity_andItCannotBeChangedLater() throws Exception {
        UserAccount owner = testData.createUser();
        UserAccount moderator = testData.createUser();
        UserAccount member = testData.createUser();
        UserAccount muted = testData.createUser();
        Community community = testData.createCommunity(owner);
        for (UserAccount u : new UserAccount[] {moderator, member, muted}) {
            communityService.joinCommunity(community.getPublicId(), u);
        }
        jdbcTemplate.update("UPDATE community_members SET role = 'MODERATOR' WHERE user_account_id = ?", moderator.getId());
        jdbcTemplate.update("UPDATE community_members SET status = 'MUTED' WHERE user_account_id = ?", muted.getId());
        UserAccount mutedModerator = testData.createUser();
        communityService.joinCommunity(community.getPublicId(), mutedModerator);
        jdbcTemplate.update("UPDATE community_members SET role = 'MODERATOR', status = 'MUTED' WHERE user_account_id = ?", mutedModerator.getId());

        Map<String, Object> signed = Map.of("communityId", community.getPublicId(), "hostedByCommunity", true);
        create(owner, event("De la comunidad", signed)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.hostedByCommunity").value(true));
        create(moderator, event("También de la comunidad", signed)).andExpect(status().isCreated());
        create(member, event("Firmada por una miembro", signed)).andExpect(status().isForbidden());
        // Silenced, a moderator cannot sign as the community either (security review of T57a)
        create(mutedModerator, event("Moderadora silenciada", signed)).andExpect(status().isForbidden());
        // A silenced member cannot add events to the community at all
        create(muted, event("Silenciada", Map.of("communityId", community.getPublicId()))).andExpect(status().isForbidden());

        UUID own = idOf(create(member, event("Mía en la comunidad", Map.of("communityId", community.getPublicId()))));
        update(member, own, Map.of("hostedByCommunity", true)).andExpect(status().isOk());
        Boolean hosted = jdbcTemplate.queryForObject("SELECT hosted_by_community FROM events WHERE public_id = ?",
                Boolean.class, own);
        assertThat(hosted).isFalse();
    }

    @Test
    void aDemotedCaptain_cannotEditTheEventsSignedByTheCommunity_butTheCurrentStaffCan() throws Exception {
        UserAccount owner = testData.createUser();
        UserAccount captain = testData.createUser();
        Community community = testData.createCommunity(owner);
        communityService.joinCommunity(community.getPublicId(), captain);
        jdbcTemplate.update("UPDATE community_members SET role = 'MODERATOR' WHERE user_account_id = ?", captain.getId());
        UUID signed = idOf(create(captain, event("Entreno fijo", Map.of("communityId", community.getPublicId(), "hostedByCommunity", true))));

        jdbcTemplate.update("UPDATE community_members SET role = 'MEMBER' WHERE user_account_id = ?", captain.getId());
        update(captain, signed, Map.of("description", "Otra cosa")).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/events/" + signed).with(auth.bearer(captain))).andExpect(jsonPath("$.canEdit").value(false));
        update(owner, signed, Map.of("description", "Traed frontal")).andExpect(status().isOk());
    }

    @Test
    void expelledOrGone_herOwnEventsInTheCommunityAreCancelled_butTheOnesSignedByItStay() throws Exception {
        UserAccount owner = testData.createUser();
        UserAccount lucia = testData.createUser();
        UserAccount marta = testData.createUser();
        UserAccount captain = testData.createUser();
        Community community = testData.createCommunity(owner);
        for (UserAccount u : new UserAccount[] {lucia, marta, captain}) {
            communityService.joinCommunity(community.getPublicId(), u);
        }
        jdbcTemplate.update("UPDATE community_members SET role = 'MODERATOR' WHERE user_account_id = ?", captain.getId());
        UUID membersOnly = idOf(create(lucia, event("Solo socias", Map.of("communityId", community.getPublicId(), "visibility", "COMMUNITY"))));
        UUID open = idOf(create(lucia, event("Abierta", Map.of("communityId", community.getPublicId()))));
        UUID outside = idOf(create(lucia, event("Fuera de la comunidad")));
        UUID martas = idOf(create(marta, event("De Marta", Map.of("communityId", community.getPublicId()))));
        UUID signed = idOf(create(captain, event("De la comunidad", Map.of("communityId", community.getPublicId(), "hostedByCommunity", true))));

        moderationService.ban(community.getPublicId(), lucia.getUsername(), "spam", owner);
        communityService.leaveCommunity(community.getPublicId(), marta);
        moderationService.ban(community.getPublicId(), captain.getUsername(), null, owner);

        assertThat(statusOf(membersOnly)).isEqualTo("CANCELLED");
        assertThat(statusOf(open)).isEqualTo("CANCELLED");
        assertThat(statusOf(martas)).isEqualTo("CANCELLED");
        assertThat(statusOf(outside)).isEqualTo("SCHEDULED");
        assertThat(statusOf(signed)).isEqualTo("SCHEDULED");
        // The expelled captain no longer edits what the community signs: she does not even see it (BUG-160, D-078)
        update(captain, signed, Map.of("description", "Enlace raro")).andExpect(status().isNotFound());
    }

    private String statusOf(UUID id) {
        return jdbcTemplate.queryForObject("SELECT status FROM events WHERE public_id = ?", String.class, id);
    }

    private Map<String, Object> event(String title) {
        return event(title, Map.of());
    }

    private Map<String, Object> event(String title, Map<String, Object> overrides) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("title", testData.uniqueName(title));
        body.put("type", "MEETUP");
        body.put("timezone", "Europe/Madrid");
        body.put("startsAt", NEXT_WEEK.toString());
        body.put("meetingPointName", "Castrelos");
        body.putAll(overrides);
        return body;
    }

    private ResultActions create(UserAccount user, Map<String, Object> body) throws Exception {
        return mockMvc.perform(post("/api/events").with(auth.bearer(user))
                .contentType(MediaType.APPLICATION_JSON).content(json(io.github.yagogefaell.asaltamontes.support.TestDataFactory.publishable(body))));
    }

    private ResultActions update(UserAccount user, UUID id, Map<String, Object> body) throws Exception {
        return mockMvc.perform(patch("/api/events/" + id).with(auth.bearer(user))
                .contentType(MediaType.APPLICATION_JSON).content(json(body)));
    }

    private UUID idOf(ResultActions result) throws Exception {
        return UUID.fromString(objectMapper.readTree(result.andReturn().getResponse().getContentAsString()).get("id").asText());
    }
}
