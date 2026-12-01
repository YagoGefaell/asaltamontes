package io.github.yagogefaell.asaltamontes.user.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;

import io.github.yagogefaell.asaltamontes.common.exceptions.BadRequestException;
import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.user.deletion.AccountPurgeService;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import io.github.yagogefaell.asaltamontes.user.service.HomeZone;

/** T59a (D-052.12): her zone is a city and its centre, rounded to ~1 km, and only she sees it. */
class HomeZoneIT extends AbstractIntegrationTest {

    @Autowired private JdbcTemplate jdbc;
    @Autowired private AccountPurgeService purgeService;

    @Test
    void theZone_isRoundedTo2Decimals_evenWhenTheClientSendsAPrecisePosition() throws Exception {
        UserAccount ana = testData.createUser();

        setZone(ana, Map.of("city", "  Vigo ", "latitude", 42.236871, "longitude", -8.712449))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.homeZone.city").value("Vigo"))
                .andExpect(jsonPath("$.homeZone.latitude").value(42.24))
                .andExpect(jsonPath("$.homeZone.longitude").value(-8.71));

        Map<String, Object> row = jdbc.queryForMap("SELECT city, home_lat, home_lng FROM user_profiles WHERE user_id = ?",
                ana.getId());
        assertThat(row.get("city")).isEqualTo("Vigo");
        assertThat((BigDecimal) row.get("home_lat")).isEqualByComparingTo("42.24");
        assertThat((BigDecimal) row.get("home_lng")).isEqualByComparingTo("-8.71");
        mockMvc.perform(get("/api/users/me").with(auth.bearer(ana)))
                .andExpect(jsonPath("$.homeZone.latitude").value(42.24));
    }

    @Test
    void theColumnsRoundToo_whateverWritesThem() {
        UserAccount ana = testData.createUser();
        jdbc.update("UPDATE user_profiles SET city = 'Vigo', home_lat = 42.236871, home_lng = -8.712449 WHERE user_id = ?",
                ana.getId());
        assertThat(jdbc.queryForObject("SELECT home_lat::text || ',' || home_lng::text FROM user_profiles WHERE user_id = ?",
                String.class, ana.getId())).isEqualTo("42.24,-8.71");
    }

    @Test
    void nobodyElse_seesHerZone() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        setZone(ana, Map.of("city", "Pontevedra", "latitude", 42.43, "longitude", -8.65)).andExpect(status().isOk());

        String profile = mockMvc.perform(get("/api/users/" + ana.getUsername()).with(auth.bearer(bea)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.homeZone").doesNotExist())
                .andReturn().getResponse().getContentAsString();
        assertThat(profile).doesNotContain("42.43", "-8.65", "Pontevedra");
        String search = mockMvc.perform(get("/api/users/search").param("query", ana.getUsername()).with(auth.bearer(bea)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(search).doesNotContain("42.43", "Pontevedra");
    }

    @Test
    void sheCanForgetIt() throws Exception {
        UserAccount ana = testData.createUser();
        setZone(ana, Map.of("city", "Vigo", "latitude", 42.24, "longitude", -8.72)).andExpect(status().isOk());

        mockMvc.perform(delete("/api/users/me/zone").with(auth.bearer(ana))).andExpect(status().isNoContent());

        mockMvc.perform(get("/api/users/me").with(auth.bearer(ana)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.homeZone").value((Object) null));
        // Forgetting a zone she does not have is not an error
        mockMvc.perform(delete("/api/users/me/zone").with(auth.bearer(ana))).andExpect(status().isNoContent());
    }

    @Test
    void anIncompleteOrImpossibleZone_isRejected() throws Exception {
        UserAccount ana = testData.createUser();
        setZone(ana, Map.of("city", "Vigo", "latitude", 42.24)).andExpect(status().isBadRequest());
        setZone(ana, Map.of("latitude", 42.24, "longitude", -8.72)).andExpect(status().isBadRequest());
        setZone(ana, Map.of("city", " ", "latitude", 42.24, "longitude", -8.72)).andExpect(status().isBadRequest());
        setZone(ana, Map.of("city", "V", "latitude", 42.24, "longitude", -8.72)).andExpect(status().isBadRequest());
        setZone(ana, Map.of("city", "x".repeat(51), "latitude", 42.24, "longitude", -8.72)).andExpect(status().isBadRequest());
        setZone(ana, Map.of("city", "Vigo", "latitude", 90.01, "longitude", -8.72)).andExpect(status().isBadRequest());
        setZone(ana, Map.of("city", "Vigo", "latitude", 42.24, "longitude", -180.5)).andExpect(status().isBadRequest());
        setZone(ana, Map.of("city", " a ", "latitude", 42.24, "longitude", -8.72)).andExpect(status().isBadRequest());
        mockMvc.perform(put("/api/users/me/zone").contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("city", "Vigo", "latitude", 42.24, "longitude", -8.72)))).andExpect(status().isUnauthorized());

        assertThat(jdbc.queryForObject("SELECT city FROM user_profiles WHERE user_id = ?", String.class, ana.getId()))
                .isNull();
    }

    @Test
    @Timeout(10)
    void aCoordinateWithAHugeScale_isRejectedAtOnce_insteadOfBurningTheCpu() throws Exception {
        // Security review of T59a: rounding 1e-100000000 to 2 decimals takes minutes; it must be a quick 400
        UserAccount ana = testData.createUser();
        for (String latitude : new String[] {"1e-100000000", "0.1234567890123456789012", "1e100000000"}) {
            mockMvc.perform(put("/api/users/me/zone").with(auth.bearer(ana)).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"city\":\"Vigo\",\"latitude\":" + latitude + ",\"longitude\":-8.72}"))
                    .andExpect(status().isBadRequest());
        }
    }

    @Test
    void roundingRefusesAHugeScale_whoeverCallsIt() {
        assertThatThrownBy(() -> HomeZone.round(new BigDecimal("1e-100000000"))).isInstanceOf(BadRequestException.class);
        assertThat(HomeZone.round(new BigDecimal("42.236871"))).isEqualByComparingTo("42.24");
    }

    @Test
    void editingTheProfile_leavesTheZoneAsItIs() throws Exception {
        UserAccount ana = testData.createUser();
        setZone(ana, Map.of("city", "Vigo", "latitude", 42.24, "longitude", -8.72)).andExpect(status().isOk());
        Map<String, Object> changes = new LinkedHashMap<>();
        changes.put("bio", "Corro por el monte");
        mockMvc.perform(patch("/api/users/me").with(auth.bearer(ana))
                        .contentType(MediaType.APPLICATION_JSON).content(json(changes)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.homeZone.city").value("Vigo"));
    }

    @Test
    void thePurge_forgetsTheZone() throws Exception {
        UserAccount ana = testData.createUser();
        setZone(ana, Map.of("city", "Vigo", "latitude", 42.24, "longitude", -8.72)).andExpect(status().isOk());
        jdbc.update("UPDATE users SET deletion_requested_at = now() - interval '15 days' WHERE id = ?", ana.getId());

        assertThat(purgeService.purge(ana.getId())).isTrue();

        Map<String, Object> row = jdbc.queryForMap("SELECT city, home_lat, home_lng FROM user_profiles WHERE user_id = ?",
                ana.getId());
        assertThat(row.values()).containsOnlyNulls();
    }

    @Test
    void theZoneIsTheCityOfHerProfile_andWritingTheCityByHandForgetsTheCentre() throws Exception {
        UserAccount ana = testData.createUser();
        setZone(ana, Map.of("city", "Vigo", "latitude", 42.24, "longitude", -8.72))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.city").value("Vigo"));

        // Same text: nothing changes
        mockMvc.perform(patch("/api/users/me").with(auth.bearer(ana))
                        .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("city", "Vigo"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.homeZone.latitude").value(42.24));
        // Another city by hand: its centre is unknown, so the zone goes until the app sends it again
        mockMvc.perform(patch("/api/users/me").with(auth.bearer(ana))
                        .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("city", "Ourense"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.city").value("Ourense"))
                .andExpect(jsonPath("$.homeZone").doesNotExist());
    }

    @Test
    void nobodyElseSeesHerCity_evenOnAPublicProfileSheFollows() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        setZone(ana, Map.of("city", "Vigo", "latitude", 42.24, "longitude", -8.72)).andExpect(status().isOk());
        mockMvc.perform(post("/api/users/" + ana.getUsername() + "/follow").with(auth.bearer(bea)));

        String body = mockMvc.perform(get("/api/users/" + ana.getUsername()).with(auth.bearer(bea)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.city").value(""))
                .andReturn().getResponse().getContentAsString();
        assertThat(body).doesNotContain("Vigo").doesNotContain("42.24");
    }

    private ResultActions setZone(UserAccount user, Map<String, Object> body) throws Exception {
        return mockMvc.perform(put("/api/users/me/zone").with(auth.bearer(user))
                .contentType(MediaType.APPLICATION_JSON).content(json(body)));
    }
}
