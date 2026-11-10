package io.github.yagogefaell.asaltamontes.user.controller;

import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;

/** BUG-043: LIKE wildcards typed in the user search must be matched literally. */
class UserSearchWildcardsIT extends AbstractIntegrationTest {

    @Test
    void underscoreAndPercentAreLiteral_notWildcards() throws Exception {
        UserAccount viewer = testData.createUser();
        testData.createUser("wcana_t");
        testData.createUser("wcanaxt");
        testData.createUser("wcpct");

        search(viewer, "wcana_t").andExpect(jsonPath("$.content[*].username", contains("wcana_t")));
        search(viewer, "wcana_").andExpect(jsonPath("$.content[*].username", contains("wcana_t")));
        search(viewer, "wcana%t").andExpect(jsonPath("$.content").isEmpty());
        search(viewer, "%").andExpect(jsonPath("$.content").isEmpty());
        search(viewer, "\\").andExpect(jsonPath("$.content").isEmpty());
    }

    private ResultActions search(UserAccount viewer, String query) throws Exception {
        return mockMvc.perform(get("/api/users/search").param("query", query).with(auth.bearer(viewer)))
                .andExpect(status().isOk());
    }
}
