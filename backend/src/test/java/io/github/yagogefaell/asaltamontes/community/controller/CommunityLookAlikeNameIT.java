package io.github.yagogefaell.asaltamontes.community.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;

/** BUG-157: a name that looks the same as another one (invisible characters, other spaces) is the same name. */
class CommunityLookAlikeNameIT extends AbstractIntegrationTest {

    @Test
    void aLookAlikeName_isTaken_andIsStoredClean() throws Exception {
        UserAccount ana = testData.createUser();
        String name = testData.uniqueName("Trail Vigo");
        create(ana, name).andExpect(status().isCreated());

        UserAccount bea = testData.createUser();
        create(bea, name.replace(' ', ' ')).andExpect(status().isConflict());
        create(bea, name.replace("Vigo", "V​igo")).andExpect(status().isConflict());

        String other = testData.uniqueName("Montes");
        create(bea, "​" + other.replace(' ', ' ')).andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value(other));
    }

    private ResultActions create(UserAccount user, String name) throws Exception {
        return mockMvc.perform(post("/api/communities").with(auth.bearer(user)).contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("name", name, "description", "Prueba", "place", testData.placeJson()))));
    }
}
