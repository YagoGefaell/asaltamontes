package io.github.yagogefaell.asaltamontes.user.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import io.github.yagogefaell.asaltamontes.auth.dto.RegisterRequest;
import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;

/** BUG-200: the literal segments of /api/users/** win over /api/users/{username}, so nobody can be called like them. */
class RouteUsernamesIT extends AbstractIntegrationTest {

    @ParameterizedTest
    @ValueSource(strings = {"search", "following", "followers", "follow", "Search", "FOLLOWERS"})
    void registeringWithARouteSegmentAnswersLikeATakenUsername(String username) throws Exception {
        RegisterRequest request = new RegisterRequest("Nueva Usuaria", username,
                testData.uniqueName("mail") + "@test.local", "password123", "password123");
        mockMvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON).content(json(request)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errors.username").value("Username ya registrado"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"search", "following", "followers", "follow", " Following "})
    void renamingToARouteSegmentAnswersLikeATakenUsername(String username) throws Exception {
        UserAccount me = testData.createUser();
        mockMvc.perform(patch("/api/users/me").with(auth.bearer(me)).contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", username))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errors.username").value("Username ya registrado"));
    }

    @Test
    void aNameThatOnlyStartsLikeARouteIsFree() throws Exception {
        UserAccount me = testData.createUser();
        String username = testData.uniqueName("search");
        mockMvc.perform(patch("/api/users/me").with(auth.bearer(me)).contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", username))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value(username));
    }
}
