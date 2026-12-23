package io.github.yagogefaell.asaltamontes.common.i18n;

import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;

/**
 * T131c part 2: one error of each domain in English with {@code Accept-Language: en}, and exactly the Spanish of
 * before without the header.
 */
class ServerLanguageDomainsIT extends AbstractIntegrationTest {

    @Test
    void events() throws Exception {
        UserAccount ana = testData.createUser();
        expect(() -> get("/api/events/" + UUID.randomUUID()).with(auth.bearer(ana)), 404, "Event not found", "Evento no encontrado");
        // A text with an argument and quotes, through MessageFormat
        expectStart(() -> get("/api/events/upcoming-near").param("limit", "0").with(auth.bearer(ana)), 400,
                "'limit' must be between 1 and ", "'limit' debe estar entre 1 y ");
    }

    @Test
    void eventForm_validationMessages() throws Exception {
        UserAccount ana = testData.createUser();
        mockMvc.perform(post("/api/events").with(auth.bearer(ana)).contentType(MediaType.APPLICATION_JSON).content("{}")
                        .header(HttpHeaders.ACCEPT_LANGUAGE, "en"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.title").value("The title is required"));
        mockMvc.perform(post("/api/events").with(auth.bearer(ana)).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.title").value("El título es obligatorio"));
    }

    @Test
    void communities() throws Exception {
        UserAccount ana = testData.createUser();
        expect(() -> get("/api/communities/" + testData.uniqueName("nope")).with(auth.bearer(ana)), 404,
                "Community not found", "Comunidad no encontrada");
    }

    @Test
    void messages() throws Exception {
        UserAccount ana = testData.createUser();
        expect(() -> get("/api/conversations/" + UUID.randomUUID()).with(auth.bearer(ana)), 404, "Chat not found", "Chat no encontrado");
    }

    @Test
    void posts() throws Exception {
        UserAccount ana = testData.createUser();
        expect(() -> get("/api/posts/" + UUID.randomUUID()).with(auth.bearer(ana)), 404, "Post not found", "Publicación no encontrada");
    }

    @Test
    void pushDevices() throws Exception {
        UserAccount ana = testData.createUser();
        expect(() -> post("/api/push/devices/" + UUID.randomUUID() + "/test").with(auth.bearer(ana)), 404,
                "Device not found", "Dispositivo no encontrado");
    }

    private void expect(Supplier<MockHttpServletRequestBuilder> request, int status, String english, String spanish)
            throws Exception {
        mockMvc.perform(request.get().header(HttpHeaders.ACCEPT_LANGUAGE, "en"))
                .andExpect(status().is(status))
                .andExpect(jsonPath("$.detail").value(english));
        mockMvc.perform(request.get())
                .andExpect(status().is(status))
                .andExpect(jsonPath("$.detail").value(spanish));
    }

    private void expectStart(Supplier<MockHttpServletRequestBuilder> request, int status, String english, String spanish)
            throws Exception {
        mockMvc.perform(request.get().header(HttpHeaders.ACCEPT_LANGUAGE, "en"))
                .andExpect(status().is(status))
                .andExpect(jsonPath("$.detail").value(startsWith(english)));
        mockMvc.perform(request.get())
                .andExpect(status().is(status))
                .andExpect(jsonPath("$.detail").value(startsWith(spanish)));
    }
}
