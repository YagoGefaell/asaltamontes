package io.github.yagogefaell.asaltamontes.community.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import io.github.yagogefaell.asaltamontes.community.domain.Community;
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

    /** BUG-179: the limits apply to the name as stored, not to the raw text. */
    @Test
    void aNameThatIsEmptyOrTooLongOnceNormalised_isA400_onCreateAndOnEdit() throws Exception {
        UserAccount ana = testData.createUser();
        String invisible = "\u200B\u200B\u200B";
        String expands = "…".repeat(100);

        create(ana, invisible).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("El nombre de la comunidad es obligatorio"));
        create(ana, expands).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("El nombre no puede superar los 100 caracteres"));

        Community community = testData.createCommunity(ana);
        edit(ana, community, invisible).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("El nombre de la comunidad es obligatorio"));
        edit(ana, community, expands).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("El nombre no puede superar los 100 caracteres"));
    }

    private ResultActions edit(UserAccount user, Community community, String name) throws Exception {
        return mockMvc.perform(patch("/api/communities/" + community.getSlug()).with(auth.bearer(user))
                .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("name", name))));
    }

    private ResultActions create(UserAccount user, String name) throws Exception {
        return mockMvc.perform(post("/api/communities").with(auth.bearer(user)).contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("name", name, "description", "Prueba", "place", testData.placeJson()))));
    }
}
