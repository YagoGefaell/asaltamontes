package io.github.yagogefaell.asaltamontes.event.controller;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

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
import io.github.yagogefaell.asaltamontes.user.service.BlockService;

/** T59a (V-1): «Próximas cerca de ti», the events of her communities and the public ones around her zone. */
class UpcomingNearIT extends AbstractIntegrationTest {

    private static final double KM_PER_DEGREE = 6371.0 * Math.PI / 180;
    /** Each test gets its own spot in the Tasman Sea, 1.5° (~165 km) from the others: no events of other tests nearby. */
    private static final AtomicInteger SPOT = new AtomicInteger();

    @Autowired private JdbcTemplate jdbc;
    @Autowired private CommunityService communityService;
    @Autowired private CommunityModerationService moderationService;
    @Autowired private BlockService blockService;

    @Test
    void nearAndSoon_soonestFirst_andFarOrLaterOnesStayOut() throws Exception {
        double[] c = spot();
        UserAccount ana = withZone(c);
        UserAccount org = testData.createUser();
        create(org, event("Cerca dia 3", c, 20, 3));
        create(org, event("Cerca dia 1", c, 5, 1));
        create(org, event("Cerca dia 2", c, 10, 2));
        create(org, event("A 40 km", c, 40, 2));
        create(org, event("Dentro de 10 dias", c, 10, 10));

        upcoming(ana)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.events[*].title").value(contains("Cerca dia 1", "Cerca dia 2", "Cerca dia 3")))
                .andExpect(jsonPath("$.days").value(7))
                .andExpect(jsonPath("$.radiusKm").value(25))
                .andExpect(jsonPath("$.events[0].attendeePreview").isArray());
    }

    @Test
    void fewerThan3InTheFirstWeek_looks14DaysAhead_and50KmAway() throws Exception {
        double[] c = spot();
        UserAccount ana = withZone(c);
        UserAccount org = testData.createUser();
        create(org, event("Cerca dia 1", c, 5, 1));
        create(org, event("A 40 km", c, 40, 2));
        create(org, event("A 60 km", c, 60, 2));
        create(org, event("Dentro de 10 dias", c, 10, 10));
        create(org, event("Dentro de 20 dias", c, 10, 20));

        upcoming(ana)
                .andExpect(jsonPath("$.events[*].title").value(contains("Cerca dia 1", "A 40 km", "Dentro de 10 dias")))
                .andExpect(jsonPath("$.days").value(14))
                .andExpect(jsonPath("$.radiusKm").value(50));
    }

    @Test
    void withoutAZone_onlyHerCommunities() throws Exception {
        double[] c = spot();
        UserAccount ana = testData.createUser();
        UserAccount owner = testData.createUser();
        Community mine = testData.createCommunity(owner);
        communityService.joinCommunity(mine.getPublicId(), ana);
        UserAccount otherOwner = testData.createUser();
        Community other = testData.createCommunity(otherOwner);
        String suffix = testData.uniqueName("");
        create(owner, inCommunity(event("De mi comunidad" + suffix, c, 300, 2), mine, "COMMUNITY"));
        create(owner, inCommunity(event("Publica de mi comunidad" + suffix, c, 600, 3), mine, "PUBLIC"));
        create(otherOwner, inCommunity(event("De otra comunidad" + suffix, c, 0, 1), other, "PUBLIC"));

        upcoming(ana)
                .andExpect(jsonPath("$.events[*].title")
                        .value(contains("De mi comunidad" + suffix, "Publica de mi comunidad" + suffix)))
                .andExpect(jsonPath("$.radiusKm").value((Object) null));
    }

    @Test
    void joiningACommunity_bringsItsEvents_andBeingBannedTakesThemAway() throws Exception {
        double[] c = spot();
        UserAccount ana = testData.createUser();
        UserAccount owner = testData.createUser();
        Community community = testData.createCommunity(owner);
        String title = testData.uniqueName("Solo socias");
        create(owner, inCommunity(event(title, c, 0, 2), community, "COMMUNITY"));

        upcoming(ana).andExpect(jsonPath("$.events[*].title").value(not(hasItem(title))));
        communityService.joinCommunity(community.getPublicId(), ana);
        upcoming(ana).andExpect(jsonPath("$.events[*].title").value(hasItem(title)));
        moderationService.ban(community.getPublicId(), ana.getUsername(), "spam", owner);
        upcoming(ana).andExpect(jsonPath("$.events[*].title").value(not(hasItem(title))));
    }

    @Test
    void draftsCancelledFinishedBlockedAndOtherCommunities_stayOut() throws Exception {
        double[] c = spot();
        UserAccount ana = withZone(c);
        UserAccount org = testData.createUser();
        create(org, event("La buena", c, 2, 1));

        Map<String, Object> draft = event("Borrador", c, 2, 1);
        draft.put("publish", false);
        create(org, draft);

        UUID cancelled = create(org, event("Cancelada", c, 2, 1));
        mockMvc.perform(post("/api/events/" + cancelled + "/cancel").with(auth.bearer(org))).andExpect(status().isOk());

        UUID finished = create(org, event("Terminada", c, 2, 1));
        jdbc.update("UPDATE events SET starts_at = now() - interval '2 days', ends_at = now() - interval '1 day' WHERE public_id = ?",
                finished);

        UserAccount blockedByHer = testData.createUser();
        create(blockedByHer, event("De una bloqueada", c, 2, 1));
        blockService.block(ana.getId(), blockedByHer.getUsername());
        UserAccount blockingHer = testData.createUser();
        create(blockingHer, event("De quien la bloquea", c, 2, 1));
        blockService.block(blockingHer.getId(), ana.getUsername());

        UserAccount leaving = testData.createUser();
        create(leaving, event("De una cuenta que se borra", c, 2, 1));
        jdbc.update("UPDATE users SET deletion_requested_at = now() WHERE id = ?", leaving.getId());

        UserAccount owner = testData.createUser();
        Community notHers = testData.createCommunity(owner);
        create(owner, inCommunity(event("Solo para sus socias", c, 2, 1), notHers, "COMMUNITY"));

        upcoming(ana).andExpect(jsonPath("$.events[*].title").value(contains("La buena")));
    }

    @Test
    void anEventInProgress_isStillThere() throws Exception {
        double[] c = spot();
        UserAccount ana = withZone(c);
        UserAccount org = testData.createUser();
        UUID started = create(org, event("Empezada", c, 3, 1));
        jdbc.update("UPDATE events SET starts_at = now() - interval '1 hour' WHERE public_id = ?", started);
        create(org, event("Manana", c, 3, 1));

        upcoming(ana)
                .andExpect(jsonPath("$.events[0].title").value("Empezada"))
                .andExpect(jsonPath("$.events[0].inProgress").value(true));
    }

    @Test
    void theLimit_isRespected_andValidated() throws Exception {
        double[] c = spot();
        UserAccount ana = withZone(c);
        UserAccount org = testData.createUser();
        create(org, event("Una", c, 1, 1));
        create(org, event("Dos", c, 1, 2));
        create(org, event("Tres", c, 1, 3));
        create(org, event("Cuatro", c, 1, 10));

        // A limit of 1 does not make it widen: there were 3 in the first week
        upcoming(ana, "1")
                .andExpect(jsonPath("$.events[*].title").value(contains("Una")))
                .andExpect(jsonPath("$.days").value(7));
        upcoming(ana, "0").andExpect(status().isBadRequest());
        upcoming(ana, "21").andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/events/upcoming-near")).andExpect(status().isUnauthorized());
    }

    @Test
    void nothingAround_isAnEmptyList() throws Exception {
        UserAccount ana = withZone(spot());
        upcoming(ana)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.events").value(empty()))
                .andExpect(jsonPath("$.days").value(14));
    }

    @Test
    void aZoneSetThroughTheApi_isUsed() throws Exception {
        double[] c = spot();
        UserAccount ana = testData.createUser();
        mockMvc.perform(put("/api/users/me/zone").with(auth.bearer(ana)).contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("city", "Mar de Tasmania", "latitude", c[0], "longitude", c[1]))))
                .andExpect(status().isOk());
        String title = testData.uniqueName("Por la costa");
        create(testData.createUser(), event(title, c, 10, 2));

        upcoming(ana).andExpect(jsonPath("$.events[*].title").value(hasItem(title)));
    }

    private static double[] spot() {
        int n = SPOT.getAndIncrement();
        return new double[] {-50 + 1.5 * (n % 10), 150 + 1.5 * (n / 10)};
    }

    private UserAccount withZone(double[] centre) {
        UserAccount user = testData.createUser();
        jdbc.update("UPDATE user_profiles SET city = 'Zona', home_lat = ?, home_lng = ? WHERE user_id = ?",
                centre[0], centre[1], user.getId());
        return user;
    }

    /** A complete, published event {@code km} north of the centre, starting in {@code days} days. */
    private static Map<String, Object> event(String title, double[] centre, double km, int days) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("title", title);
        body.put("type", "MEETUP");
        body.put("timezone", "Europe/Madrid");
        body.put("startsAt", Instant.now().plus(Duration.ofDays(days)).truncatedTo(ChronoUnit.SECONDS).toString());
        body.put("meetingPointName", "Playa");
        body.put("latitude", centre[0] + km / KM_PER_DEGREE);
        body.put("longitude", centre[1]);
        body.put("distanceKm", 8);
        body.put("level", "ALL");
        body.put("terrain", "MIXED");
        body.put("publish", true);
        return body;
    }

    private static Map<String, Object> inCommunity(Map<String, Object> body, Community community, String visibility) {
        body.put("communityId", community.getPublicId());
        body.put("visibility", visibility);
        return body;
    }

    private UUID create(UserAccount user, Map<String, Object> body) throws Exception {
        String response = mockMvc.perform(post("/api/events").with(auth.bearer(user))
                        .contentType(MediaType.APPLICATION_JSON).content(json(io.github.yagogefaell.asaltamontes.support.TestDataFactory.publishable(body))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return UUID.fromString(objectMapper.readTree(response).get("id").asText());
    }

    private ResultActions upcoming(UserAccount user) throws Exception {
        return mockMvc.perform(get("/api/events/upcoming-near").with(auth.bearer(user)));
    }

    private ResultActions upcoming(UserAccount user, String limit) throws Exception {
        return mockMvc.perform(get("/api/events/upcoming-near").param("limit", limit).with(auth.bearer(user)));
    }
}
