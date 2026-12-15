package io.github.yagogefaell.asaltamontes.event.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;

import com.fasterxml.jackson.databind.JsonNode;

import io.github.yagogefaell.asaltamontes.community.domain.Community;
import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;

/**
 * T60a: a shared link of a public event, without a session. Only published, public, not over; only the reduced data
 * (no faces, no names, no meeting point); the page carries the Open Graph tags escaped.
 */
class PublicEventIT extends AbstractIntegrationTest {

    @Autowired private JdbcTemplate jdbc;

    @Test
    void aPublicEvent_isReadWithoutASession_withOnlyTheReducedData() throws Exception {
        UserAccount ana = testData.createUser();
        UUID id = create(ana, event("Rodaje por Castrelos", Map.of()));
        mockMvc.perform(post("/api/events/" + id + "/join").with(auth.bearer(testData.createUser()))).andExpect(status().isOk());

        String body = mockMvc.perform(get("/api/public/events/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Rodaje por Castrelos"))
                .andExpect(jsonPath("$.city").value("Vigo"))
                .andExpect(jsonPath("$.attendeeCount").value(2))
                .andExpect(jsonPath("$.communityName").isEmpty())
                .andReturn().getResponse().getContentAsString();

        // A new field must be a decision, not an accident: this list is the whole public contract
        JsonNode json = objectMapper.readTree(body);
        List<String> fields = new ArrayList<>();
        json.fieldNames().forEachRemaining(fields::add);
        assertThat(fields).containsExactlyInAnyOrder("id", "title", "type", "startsAt", "timezone", "durationMin", "city",
                "distanceKm", "elevationGainM", "level", "terrain", "paceMinSPerKm", "paceMaxSPerKm", "noOneLeftBehind",
                "capacity", "attendeeCount", "communityName", "communitySlug");
        assertThat(body).doesNotContain(ana.getUsername()).doesNotContain("Puerta del parque");
    }

    @Test
    void whatIsNotPublic_isTheSame404() throws Exception {
        UserAccount owner = testData.createUser();
        Community community = testData.createCommunity(owner);
        UUID membersOnly = create(owner, event("Solo socias", Map.of("communityId", community.getPublicId(), "visibility", "COMMUNITY")));
        UUID friends = create(owner, event("Amigas", Map.of("visibility", "FRIENDS", "customVisibility", true)));
        UUID draft = create(owner, event("Borrador", Map.of("publish", false)));
        UUID cancelled = create(owner, event("Cancelada", Map.of()));
        mockMvc.perform(post("/api/events/" + cancelled + "/cancel").with(auth.bearer(owner))).andExpect(status().isOk());
        UUID past = create(owner, event("Pasada", Map.of()));
        jdbc.update("UPDATE events SET starts_at = now() - interval '2 days', ends_at = now() - interval '1 day' WHERE public_id = ?", past);
        UserAccount leaving = testData.createUser();
        UUID ofLeaving = create(leaving, event("De quien se va", Map.of()));
        jdbc.update("UPDATE users SET deletion_requested_at = now() WHERE id = ?", leaving.getId());
        UserAccount suspended = testData.createUser();
        UUID ofSuspended = create(suspended, event("De una suspendida", Map.of()));
        jdbc.update("UPDATE users SET suspended_permanently = true WHERE id = ?", suspended.getId());

        for (UUID id : List.of(membersOnly, friends, draft, cancelled, past, ofLeaving, ofSuspended, UUID.randomUUID())) {
            mockMvc.perform(get("/api/public/events/" + id)).andExpect(status().isNotFound());
            mockMvc.perform(get("/q/" + id)).andExpect(status().isNotFound());
        }
        mockMvc.perform(get("/q/no-es-un-id")).andExpect(status().isNotFound());
    }

    @Test
    void theLinkPage_hasTheOpenGraphTags_escaped_andNoMeetingPoint() throws Exception {
        UserAccount ana = testData.createUser();
        UUID id = create(ana, event("Trail \"nocturno\" <script>alert(1)</script>", Map.of()));

        String html = mockMvc.perform(get("/q/" + id))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(html).contains("<meta property=\"og:title\" content=\"Trail &quot;nocturno&quot; &lt;script&gt;alert(1)&lt;/script&gt;\">");
        assertThat(html).doesNotContain("<script>alert(1)</script>");
        assertThat(html).contains("og:description").contains(" · Vigo · 8 km · Todos los niveles");
        assertThat(html).contains("/q/" + id).contains("/icon-512.png").contains("noindex");
        assertThat(html).contains("location.replace(\"/quedada/" + id + "\")");
        assertThat(html).doesNotContain("Puerta del parque").doesNotContain(ana.getUsername());
    }

    @Test
    void anOfficialCommunity_isNamed_aPersonNever() throws Exception {
        UserAccount owner = testData.createUser();
        Community official = testData.createCommunity(owner);
        jdbc.update("UPDATE communities SET verified_at = now() WHERE id = ?", official.getId());
        UUID signed = create(owner, event("De la comunidad", Map.of("communityId", official.getPublicId(), "hostedByCommunity", true)));
        UUID hers = create(owner, event("Suya en la comunidad", Map.of("communityId", official.getPublicId())));

        mockMvc.perform(get("/api/public/events/" + signed)).andExpect(jsonPath("$.communityName").value(official.getName()));
        mockMvc.perform(get("/api/public/events/" + hers)).andExpect(jsonPath("$.communityName").isEmpty());
    }

    private Map<String, Object> event(String title, Map<String, Object> extra) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("title", title);
        body.put("type", "MEETUP");
        body.put("timezone", "Europe/Madrid");
        body.put("startsAt", Instant.now().plus(3, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS).toString());
        body.put("meetingPointName", "Puerta del parque");
        body.put("latitude", 42.21);
        body.put("longitude", -8.72);
        body.put("city", "Vigo");
        body.put("distanceKm", 8);
        body.put("level", "ALL");
        body.put("terrain", "MIXED");
        body.put("publish", true);
        body.putAll(extra);
        return body;
    }

    private UUID create(UserAccount user, Map<String, Object> body) throws Exception {
        String response = mockMvc.perform(post("/api/events").with(auth.bearer(user))
                        .contentType(MediaType.APPLICATION_JSON).content(json(io.github.yagogefaell.asaltamontes.support.TestDataFactory.publishable(body))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return UUID.fromString(objectMapper.readTree(response).get("id").asText());
    }
}
