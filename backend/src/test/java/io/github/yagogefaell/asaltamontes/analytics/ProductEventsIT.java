package io.github.yagogefaell.asaltamontes.analytics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;

import com.fasterxml.jackson.databind.JsonNode;

import io.github.yagogefaell.asaltamontes.analytics.domain.ProductEventName;
import io.github.yagogefaell.asaltamontes.analytics.maintenance.ProductEventRetentionService;
import io.github.yagogefaell.asaltamontes.analytics.service.ProductEventRecorded;
import io.github.yagogefaell.asaltamontes.community.domain.Community;
import io.github.yagogefaell.asaltamontes.community.domain.CommunityVisibility;
import io.github.yagogefaell.asaltamontes.community.dto.CreateCommunityDto;
import io.github.yagogefaell.asaltamontes.community.service.CommunityService;
import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.user.deletion.AccountPurgeService;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import io.github.yagogefaell.asaltamontes.user.export.DataExportService;

/**
 * T69a: each product event of Phase 1 is written with its allowed props only, the origin comes with the requests the app
 * already makes, nothing personal is stored, and the rows go with the account and after 13 months.
 */
class ProductEventsIT extends AbstractIntegrationTest {

    private static final Instant NEXT_WEEK = Instant.now().plus(7, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);

    @Autowired private JdbcTemplate jdbc;
    @Autowired private CommunityService communityService;
    @Autowired private ApplicationEventPublisher publisher;
    @Autowired private ProductEventRetentionService retention;
    @Autowired private AccountPurgeService purgeService;
    @Autowired private DataExportService exportService;

    @Test
    void publishing_recordsWhoSignsIt_itsType_andTheOptionalFieldsFilled_butNotADraft() throws Exception {
        UserAccount ana = testData.createUser();
        UUID published = idOf(create(ana, body(Map.of("publish", true, "description", "Suave",
                "capacity", 12, "paceMinSPerKm", 330, "routeUrl", "https://www.strava.com/routes/1"))));
        UUID draft = idOf(create(ana, body(Map.of("publish", false))));

        List<Map<String, Object>> rows = awaitRows("quedada_publicada", published, 1);
        assertThat(rows.get(0).get("user_id")).isEqualTo(ana.getId());
        JsonNode props = props(rows.get(0));
        assertThat(props.get("organizer").asText()).isEqualTo("USER");
        assertThat(props.get("type").asText()).isEqualTo("MEETUP");
        assertThat(texts(props.get("filled"))).containsExactly("capacity", "description", "pace", "route");
        assertThat(props.size()).isEqualTo(3);

        // The draft counts when it is published, not before
        assertThat(rows("quedada_publicada", draft)).isEmpty();
        mockMvc.perform(post("/api/events/" + draft + "/publish").with(auth.bearer(ana))).andExpect(status().isOk());
        assertThat(texts(props(awaitRows("quedada_publicada", draft, 1).get(0)).get("filled"))).isEmpty();
    }

    @Test
    void aView_isMeasuredOnlyWithAnOrigin_oncePerHalfHour_andAnUnknownOneIsOther_neverItsText() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        UserAccount cris = testData.createUser();
        UUID id = idOf(create(ana, body(Map.of())));

        mockMvc.perform(get("/api/events/" + id).with(auth.bearer(bea))).andExpect(status().isOk());
        mockMvc.perform(get("/api/events/" + id).param("origin", "<script>ana@mail.com").with(auth.bearer(bea)))
                .andExpect(status().isOk());
        // A reload (or a repeated request) is not another view
        mockMvc.perform(get("/api/events/" + id).param("origin", "HOME").with(auth.bearer(bea))).andExpect(status().isOk());
        mockMvc.perform(get("/api/events/" + id).param("origin", "map").with(auth.bearer(cris))).andExpect(status().isOk());

        List<Map<String, Object>> views = awaitRows("quedada_vista", id, 2);
        assertThat(views).extracting(row -> props(row).get("origin").asText()).containsExactly("OTHER", "MAP");
        assertThat(views).extracting(row -> row.get("user_id")).containsExactly(bea.getId(), cris.getId());
        assertThat(rows("enlace_quedada_abierto", id)).isEmpty();
    }

    @Test
    void aSharedLink_isMeasuredOpened_withASession_andWithout_butNotByThePreviewOfWhatsApp() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        UUID id = idOf(create(ana, body(Map.of())));

        mockMvc.perform(get("/q/" + id)).andExpect(status().isOk());
        mockMvc.perform(get("/api/public/events/" + id)).andExpect(status().isOk());
        mockMvc.perform(get("/api/events/" + id).param("origin", "LINK").with(auth.bearer(bea))).andExpect(status().isOk());

        List<Map<String, Object>> opened = awaitRows("enlace_quedada_abierto", id, 2);
        assertThat(opened.get(0).get("user_id")).isNull();
        assertThat(props(opened.get(0)).get("session").asBoolean()).isFalse();
        assertThat(opened.get(1).get("user_id")).isEqualTo(bea.getId());
        assertThat(props(opened.get(1)).get("session").asBoolean()).isTrue();
        assertThat(props(awaitRows("quedada_vista", id, 1).get(0)).get("origin").asText()).isEqualTo("LINK");
    }

    @Test
    void sharing_isMeasuredWithItsChannel_andOnlyForAnEventSheCanSee() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        UUID id = idOf(create(ana, body(Map.of())));
        UUID draft = idOf(create(ana, body(Map.of("publish", false))));

        mockMvc.perform(post("/api/events/" + id + "/shared").param("channel", "WHATSAPP").with(auth.bearer(bea)))
                .andExpect(status().isNoContent());
        mockMvc.perform(post("/api/events/" + id + "/shared").param("channel", "telegram").with(auth.bearer(bea)))
                .andExpect(status().isNoContent());
        mockMvc.perform(post("/api/events/" + draft + "/shared").with(auth.bearer(bea))).andExpect(status().isNotFound());
        mockMvc.perform(post("/api/events/" + id + "/shared")).andExpect(status().isUnauthorized());

        List<Map<String, Object>> shared = awaitRows("enlace_quedada_compartido", id, 2);
        assertThat(props(shared.get(0)).get("channel").asText()).isEqualTo("WHATSAPP");
        assertThat(props(shared.get(1)).size()).isZero();
        assertThat(rows("enlace_quedada_compartido", draft)).isEmpty();
    }

    @Test
    void attendance_isMeasuredWhenItChanges_withItsOrigin() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        UUID id = idOf(create(ana, body(Map.of("capacity", 2))));

        mockMvc.perform(post("/api/events/" + id + "/maybe").param("origin", "HOME").with(auth.bearer(bea))).andExpect(status().isOk());
        mockMvc.perform(post("/api/events/" + id + "/join").param("origin", "NOTIFICATION").with(auth.bearer(bea))).andExpect(status().isOk());
        // Already going: nothing changes, nothing is measured
        mockMvc.perform(post("/api/events/" + id + "/join").param("origin", "MAP").with(auth.bearer(bea))).andExpect(status().isOk());
        mockMvc.perform(post("/api/events/" + id + "/leave").with(auth.bearer(bea))).andExpect(status().isOk());
        mockMvc.perform(post("/api/events/" + id + "/join").param("origin", "COMMUNITY").with(auth.bearer(bea))).andExpect(status().isOk());

        List<Map<String, Object>> changes = awaitRows("asistencia_cambiada", id, 4);
        assertThat(changes).extracting(row -> props(row).path("status").asText() + "/" + props(row).path("origin").asText(""))
                .containsExactly("MAYBE/HOME", "GOING/NOTIFICATION", "CANCELLED/", "GOING/COMMUNITY");
        assertThat(changes).extracting(row -> row.get("user_id")).containsOnly(bea.getId());
    }

    @Test
    void joiningACommunity_directlyOrByRequest_isMeasuredForHer() throws Exception {
        UserAccount owner = testData.createUser();
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        Community open = testData.createCommunity(owner);
        Community closed = communityService.create(new CreateCommunityDto(testData.uniqueName("privada"), "x", null, null,
                CommunityVisibility.PRIVATE, testData.place()), owner);

        communityService.joinCommunity(open.getPublicId(), ana);
        communityService.joinCommunity(closed.getPublicId(), bea);
        mockMvc.perform(post("/api/communities/" + closed.getPublicId() + "/requests/" + bea.getUsername() + "/approve")
                .with(auth.bearer(owner))).andExpect(status().is2xxSuccessful());

        Map<String, Object> direct = awaitCommunityRows(open, 1).get(0);
        assertThat(direct.get("user_id")).isEqualTo(ana.getId());
        assertThat(props(direct).get("via").asText()).isEqualTo("DIRECT");
        Map<String, Object> approved = awaitCommunityRows(closed, 1).get(0);
        assertThat(approved.get("user_id")).isEqualTo(bea.getId());
        assertThat(props(approved).get("via").asText()).isEqualTo("REQUEST");
    }

    @Test
    void aReport_isMeasuredWithoutWhoNorWhat() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        UUID id = idOf(create(ana, body(Map.of())));
        long before = jdbc.queryForObject("SELECT count(*) FROM product_events WHERE name = 'reporte_creado'", Long.class);

        Map<String, Object> report = new HashMap<>();
        report.put("targetType", "EVENT");
        report.put("target", id.toString());
        report.put("reason", "OTHER");
        report.put("details", "Texto libre que no se mide");
        mockMvc.perform(post("/api/reports").with(auth.bearer(bea)).contentType(MediaType.APPLICATION_JSON).content(json(report)))
                .andExpect(status().is2xxSuccessful());

        await().atMost(Duration.ofSeconds(10)).until(() ->
                jdbc.queryForObject("SELECT count(*) FROM product_events WHERE name = 'reporte_creado'", Long.class) > before);
        Map<String, Object> row = jdbc.queryForMap("SELECT * FROM product_events WHERE name = 'reporte_creado' ORDER BY id DESC LIMIT 1");
        assertThat(row.get("user_id")).isNull();
        assertThat(row.get("event_id")).isNull();
        assertThat(row.get("community_id")).isNull();
        assertThat(props(row).get("target").asText()).isEqualTo("EVENT");
        assertThat(props(row).get("reason").asText()).isEqualTo("OTHER");
        assertThat(props(row).size()).isEqualTo(2);
    }

    @Test
    void theWhitelist_dropsUnknownKeys_freeText_andValuesOutOfTheList() {
        UserAccount ana = testData.createUser();
        Map<String, Object> props = new HashMap<>();
        props.put("origin", "HOME");
        props.put("ip", "203.0.113.7");
        props.put("userAgent", "Mozilla/5.0");
        props.put("note", "ana@mail.com");
        publisher.publishEvent(new ProductEventRecorded(ProductEventName.QUEDADA_VISTA, ana.getId(), null, null, props));
        publisher.publishEvent(new ProductEventRecorded(ProductEventName.ASISTENCIA_CAMBIADA, ana.getId(), null, null,
                Map.of("status", "Lo que sea", "origin", List.of("HOME"))));

        List<Map<String, Object>> rows = await().atMost(Duration.ofSeconds(10)).until(() -> jdbc.queryForList(
                "SELECT name, props::text AS props FROM product_events WHERE user_id = ? ORDER BY id", ana.getId()), list -> list.size() == 2);
        assertThat(rows.get(0).get("props")).isEqualTo("{\"origin\": \"HOME\"}");
        assertThat(rows.get(1).get("props")).isEqualTo("{}");
    }

    @Test
    void herExport_includesWhatWasMeasuredOfHer() throws Exception {
        UserAccount ana = testData.createUser();
        UUID id = idOf(create(testData.createUser(), body(Map.of())));
        mockMvc.perform(get("/api/events/" + id).param("origin", "SEARCH").with(auth.bearer(ana))).andExpect(status().isOk());
        awaitRows("quedada_vista", id, 1);

        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        exportService.write(ana.getId(), out);

        JsonNode measured = objectMapper.readTree(out.toByteArray()).get("productEvents");
        assertThat(measured).hasSize(1);
        assertThat(measured.get(0).get("name").asText()).isEqualTo("quedada_vista");
        assertThat(measured.get(0).get("eventId").asText()).isEqualTo(id.toString());
        assertThat(objectMapper.readTree(measured.get(0).get("props").asText()).get("origin").asText()).isEqualTo("SEARCH");
    }

    @Test
    void deletingTheAccount_leavesHerEventsAnonymous() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        UUID id = idOf(create(bea, body(Map.of())));
        mockMvc.perform(get("/api/events/" + id).param("origin", "HOME").with(auth.bearer(ana))).andExpect(status().isOk());
        awaitRows("quedada_vista", id, 1);

        jdbc.update("UPDATE users SET deletion_requested_at = now() - interval '15 days' WHERE id = ?", ana.getId());
        await().atMost(Duration.ofSeconds(10)).until(() -> purgeService.purge(ana.getId()));

        assertThat(jdbc.queryForObject("SELECT count(*) FROM product_events WHERE user_id = ?", Long.class, ana.getId())).isZero();
        assertThat(rows("quedada_vista", id)).hasSize(1).first().satisfies(row -> assertThat(row.get("user_id")).isNull());
    }

    @Test
    void retention_deletesWhatIsOlderThan13Months() {
        UserAccount ana = testData.createUser();
        Instant now = Instant.now();
        jdbc.update("INSERT INTO product_events (name, user_id, created_at) VALUES ('quedada_vista', ?, ?), ('quedada_vista', ?, ?)",
                ana.getId(), Timestamp.from(now.minus(400, ChronoUnit.DAYS)), ana.getId(), Timestamp.from(now.minus(380, ChronoUnit.DAYS)));

        retention.purge(now);

        assertThat(jdbc.queryForList("SELECT created_at FROM product_events WHERE user_id = ?", Timestamp.class, ana.getId()))
                .singleElement().satisfies(kept -> assertThat(kept.toInstant()).isAfter(now.minus(390, ChronoUnit.DAYS)));
    }

    // ---- helpers ----

    private List<Map<String, Object>> rows(String name, UUID eventId) {
        return jdbc.queryForList("""
                SELECT pe.user_id, pe.community_id, pe.props::text AS props FROM product_events pe JOIN events e ON e.id = pe.event_id
                WHERE pe.name = ? AND e.public_id = ? ORDER BY pe.id""", name, eventId);
    }

    private List<Map<String, Object>> awaitRows(String name, UUID eventId, int expected) {
        List<Map<String, Object>> rows = await().atMost(Duration.ofSeconds(10))
                .until(() -> rows(name, eventId), list -> list.size() >= expected);
        assertThat(rows).hasSize(expected);
        return rows;
    }

    private List<Map<String, Object>> awaitCommunityRows(Community community, int expected) {
        return await().atMost(Duration.ofSeconds(10)).until(() -> jdbc.queryForList(
                "SELECT user_id, props::text AS props FROM product_events WHERE name = 'comunidad_unida' AND community_id = ? ORDER BY id",
                community.getId()), list -> list.size() == expected);
    }

    private JsonNode props(Map<String, Object> row) {
        try {
            return objectMapper.readTree(String.valueOf(row.get("props")));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static List<String> texts(JsonNode array) {
        List<String> values = new java.util.ArrayList<>();
        array.forEach(item -> values.add(item.asText()));
        return values;
    }

    private Map<String, Object> body(Map<String, Object> overrides) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("title", testData.uniqueName("Quedada"));
        body.put("type", "MEETUP");
        body.put("timezone", "Europe/Madrid");
        body.put("startsAt", NEXT_WEEK.toString());
        body.put("meetingPointName", "Castrelos");
        body.put("latitude", 42.21);
        body.put("longitude", -8.72);
        body.put("distanceKm", 8);
        body.put("level", "BEGINNER");
        body.put("terrain", "ROAD");
        body.putAll(overrides);
        return body;
    }

    private ResultActions create(UserAccount user, Map<String, Object> body) throws Exception {
        return mockMvc.perform(post("/api/events").with(auth.bearer(user)).contentType(MediaType.APPLICATION_JSON).content(json(io.github.yagogefaell.asaltamontes.support.TestDataFactory.publishable(body))))
                .andExpect(status().isCreated());
    }

    private UUID idOf(ResultActions result) throws Exception {
        return UUID.fromString(objectMapper.readTree(result.andReturn().getResponse().getContentAsString()).get("id").asText());
    }
}
