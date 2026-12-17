package io.github.yagogefaell.asaltamontes.user.controller;

import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;

/** BUG-196: the user search only sorts by public fields; private ones would be an ordering oracle. */
class UserSearchSortIT extends AbstractIntegrationTest {

    @ParameterizedTest
    @ValueSource(strings = {"email", "passwordHash", "profile.birthDate", "profile.phoneNumber", "role",
            "accountType", "id", "username,asc&sort=email"})
    void privateOrInternalFields_areRejected(String sort) throws Exception {
        UserAccount viewer = testData.createUser();

        mockMvc.perform(withSort(get("/api/users/search"), sort).with(auth.bearer(viewer)))
                .andExpect(status().isBadRequest());
        mockMvc.perform(withSort(get("/api/users/search").param("query", "bsort"), sort).with(auth.bearer(viewer)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void username_sortsBothWays_andIsTheDefault() throws Exception {
        UserAccount viewer = testData.createUser();
        testData.createUser("bsortbea");
        testData.createUser("bsortana");

        mockMvc.perform(get("/api/users/search").param("query", "bsort").with(auth.bearer(viewer)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].username", contains("bsortana", "bsortbea")));
        mockMvc.perform(get("/api/users/search").param("query", "bsort").param("sort", "username,desc")
                        .with(auth.bearer(viewer)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].username", contains("bsortbea", "bsortana")));
        mockMvc.perform(get("/api/users/search").param("sort", "username,asc").with(auth.bearer(viewer)))
                .andExpect(status().isOk());
    }

    private static MockHttpServletRequestBuilder withSort(MockHttpServletRequestBuilder request, String sort) {
        for (String value : sort.split("&sort=")) {
            request = request.param("sort", value);
        }
        return request;
    }
}
