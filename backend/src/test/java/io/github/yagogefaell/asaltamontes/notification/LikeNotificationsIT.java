package io.github.yagogefaell.asaltamontes.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;

import com.fasterxml.jackson.databind.JsonNode;

import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;

/** T55e (D-050): likes on a post or a comment notify their author, grouped while unread. Only her own bell is read. */
class LikeNotificationsIT extends AbstractIntegrationTest {

    @Autowired private JdbcTemplate jdbc;

    @Test
    void likesOnHerPost_areOneGroupedNotification_repeatsAndHerOwnDoNotCount_andUnlikeKeepsIt() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        UserAccount eva = testData.createUser();
        String post = createPost(ana);

        likePost(ana, post);                       // her own like: nothing
        likePost(bea, post);
        likePost(bea, post);                       // repeated: idempotent and silent
        likePost(eva, post);
        awaitActions(ana, 2);

        List<JsonNode> items = items(ana);
        assertThat(items).hasSize(1);
        JsonNode n = items.get(0);
        assertThat(n.get("type").asText()).isEqualTo("POST_LIKED");
        assertThat(n.get("actorCount").asInt()).isEqualTo(2);
        assertThat(n.get("target").get("type").asText()).isEqualTo("POST");
        assertThat(n.get("target").get("ref").asText()).isEqualTo(post);

        mockMvc.perform(delete("/api/posts/" + post + "/like").with(auth.bearer(eva))).andExpect(status().isOk());
        assertThat(items(ana)).hasSize(1);
    }

    @Test
    void accountsTakingTurnsAtUnlikeAndLike_doNotInflateTheGroup() throws Exception {
        UserAccount ana = testData.createUser();
        List<UserAccount> others = List.of(testData.createUser(), testData.createUser(), testData.createUser(), testData.createUser());
        String post = createPost(ana);
        for (UserAccount other : others) {
            likePost(other, post);
        }
        awaitActions(ana, 4);
        // Each one leaves and comes back, in turns: none of them is among the latest 3 when she likes again
        for (int round = 0; round < 2; round++) {
            for (UserAccount other : others) {
                mockMvc.perform(delete("/api/posts/" + post + "/like").with(auth.bearer(other))).andExpect(status().isOk());
                likePost(other, post);
            }
        }
        // A fresh one still counts: once it shows, the turns before it are known to be done
        likePost(testData.createUser(), post);
        awaitActions(ana, 5);
        assertThat(items(ana)).singleElement().satisfies(n -> assertThat(n.get("actorCount").asInt()).isEqualTo(5));
    }

    @Test
    void aLikeOnHerComment_pointsToTheCommentAndCarriesThePost() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        String post = createPost(ana);
        String comment = comment(bea, post, "¡Qué buena pinta tiene esta ruta!");

        mockMvc.perform(put("/api/posts/" + post + "/comments/" + comment + "/like").with(auth.bearer(ana))).andExpect(status().isOk());
        awaitActions(bea, 1);

        JsonNode n = items(bea).get(0);
        assertThat(n.get("type").asText()).isEqualTo("COMMENT_LIKED");
        assertThat(n.get("target").get("type").asText()).isEqualTo("COMMENT");
        assertThat(n.get("target").get("ref").asText()).isEqualTo(comment);
        assertThat(n.get("payload").get("postId").asText()).isEqualTo(post);
        assertThat(n.get("payload").get("excerpt").asText()).isEqualTo("¡Qué buena pinta tiene esta ruta!");
    }

    @Test
    void herSwitchTurnsThemOff() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        UserAccount eva = testData.createUser();
        mockMvc.perform(patch("/api/notifications/preferences").with(auth.bearer(ana)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"types\":{\"POST_LIKED\":false}}")).andExpect(status().isOk());
        String post = createPost(ana);
        likePost(bea, post);
        // A comment on the same post still notifies: wait for it, then the like is known to be skipped
        comment(eva, post, "Me apunto");
        awaitActions(ana, 1);
        assertThat(items(ana)).extracting(n -> n.get("type").asText()).containsExactly("POST_COMMENT");
    }

    private String createPost(UserAccount user) throws Exception {
        return objectMapper.readTree(mockMvc.perform(post("/api/posts").with(auth.bearer(user)).contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("body", "salida")))).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString()).get("id").asText();
    }

    private String comment(UserAccount user, String post, String text) throws Exception {
        return objectMapper.readTree(mockMvc.perform(post("/api/posts/" + post + "/comments").with(auth.bearer(user))
                .contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(Map.of("body", text))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asText();
    }

    private void likePost(UserAccount user, String post) throws Exception {
        mockMvc.perform(put("/api/posts/" + post + "/like").with(auth.bearer(user))).andExpect(status().isOk());
    }

    private List<JsonNode> items(UserAccount user) throws Exception {
        List<JsonNode> items = new ArrayList<>();
        objectMapper.readTree(mockMvc.perform(get("/api/notifications?limit=50").with(auth.bearer(user))).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString()).get("items").forEach(items::add);
        return items;
    }

    /** Made asynchronously after the commit: wait until her rows add up to {@code expected} actions. */
    private void awaitActions(UserAccount user, int expected) {
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertThat(jdbc.queryForObject(
                "SELECT coalesce(sum(actor_count), 0) FROM notifications WHERE recipient_id = ?", Integer.class, user.getId()))
                .isEqualTo(expected));
    }
}
