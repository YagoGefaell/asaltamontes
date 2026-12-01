package io.github.yagogefaell.asaltamontes.post.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;

import com.fasterxml.jackson.databind.JsonNode;

import io.github.yagogefaell.asaltamontes.community.domain.Community;
import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.user.deletion.AccountPurgeService;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;

/**
 * T50a: «me gusta» on comments. Every assertion reads the comments of the test's own post, never a global paged list
 * (BUG-131).
 */
class CommentLikeIT extends AbstractIntegrationTest {

    @Autowired private JdbcTemplate jdbc;
    @Autowired private AccountPurgeService purgeService;

    @Test
    void likeAndUnlike_areIdempotent_andTheListingSaysHowManyAndWhetherMine() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        UserAccount carla = testData.createUser();
        String post = profilePost(ana);
        String comment = comment(ana, post, "qué buena salida");

        likeComment(bea, post, comment).andExpect(status().isOk())
                .andExpect(jsonPath("$.likedByMe").value(true)).andExpect(jsonPath("$.likeCount").value(1));
        likeComment(bea, post, comment).andExpect(status().isOk()).andExpect(jsonPath("$.likeCount").value(1));
        likeComment(carla, post, comment).andExpect(status().isOk()).andExpect(jsonPath("$.likeCount").value(2));

        JsonNode asBea = firstComment(bea, post);
        assertThat(asBea.get("likeCount").asLong()).isEqualTo(2);
        assertThat(asBea.get("likedByMe").asBoolean()).isTrue();
        assertThat(firstComment(ana, post).get("likedByMe").asBoolean()).isFalse();

        unlikeComment(bea, post, comment).andExpect(status().isOk())
                .andExpect(jsonPath("$.likedByMe").value(false)).andExpect(jsonPath("$.likeCount").value(1));
        unlikeComment(bea, post, comment).andExpect(status().isOk()).andExpect(jsonPath("$.likeCount").value(1));
        assertThat(firstComment(bea, post).get("likedByMe").asBoolean()).isFalse();
    }

    @Test
    void aCommentOfAnotherPost_orUnknown_is404() throws Exception {
        UserAccount ana = testData.createUser();
        String post = profilePost(ana);
        String other = profilePost(ana);
        String comment = comment(ana, other, "en la otra");

        likeComment(ana, post, comment).andExpect(status().isNotFound());
        likeComment(ana, post, java.util.UUID.randomUUID().toString()).andExpect(status().isNotFound());
        unlikeComment(ana, post, comment).andExpect(status().isNotFound());
        assertThat(rows(comment)).isZero();
    }

    @Test
    void inACommunity_onlyItsMembersLike_andAPrivateOneIsHiddenFromOthers() throws Exception {
        UserAccount owner = testData.createUser();
        UserAccount outsider = testData.createUser();
        Community community = testData.createCommunity(owner);
        String post = communityPost(owner, community);
        String comment = comment(owner, post, "hola");

        likeComment(outsider, post, comment).andExpect(status().isForbidden());

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch("/api/communities/" + community.getSlug())
                .with(auth.bearer(owner)).contentType(MediaType.APPLICATION_JSON).content(json(Map.of("visibility", "PRIVATE"))))
                .andExpect(status().is2xxSuccessful());
        likeComment(outsider, post, comment).andExpect(status().isNotFound());
        assertThat(rows(comment)).isZero();
    }

    @Test
    void aBlockEitherWayWithTheAuthorOfTheComment_hidesIt() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        UserAccount carla = testData.createUser();
        String post = profilePost(ana);
        String comment = comment(carla, post, "de Carla");

        mockMvc.perform(post("/api/users/" + carla.getUsername() + "/block").with(auth.bearer(bea))).andExpect(status().is2xxSuccessful());
        likeComment(bea, post, comment).andExpect(status().isNotFound());
        UserAccount dora = testData.createUser();
        mockMvc.perform(post("/api/users/" + dora.getUsername() + "/block").with(auth.bearer(carla))).andExpect(status().is2xxSuccessful());
        likeComment(dora, post, comment).andExpect(status().isNotFound());
        assertThat(rows(comment)).isZero();
    }

    @Test
    void likesOfAnAccountThatIsLeaving_doNotCount_andThePurgeDeletesThem() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount leaving = testData.createUser();
        String post = profilePost(ana);
        String comment = comment(ana, post, "hola");
        likeComment(leaving, post, comment).andExpect(status().isOk());
        likeComment(ana, post, comment).andExpect(status().isOk());

        jdbc.update("UPDATE users SET deletion_requested_at = now() - interval '40 days' WHERE id = ?", leaving.getId());
        assertThat(firstComment(ana, post).get("likeCount").asLong()).isEqualTo(1);

        // BUG-153: the purge skips a row another transaction holds (SKIP LOCKED), e.g. the last-active day written in the
        // background after her own requests; the job tries again later, the test waits for it
        org.awaitility.Awaitility.await().atMost(java.time.Duration.ofSeconds(10)).until(() -> purgeService.purge(leaving.getId()));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM post_comment_likes WHERE user_id = ?", Integer.class, leaving.getId())).isZero();
        assertThat(rows(comment)).isEqualTo(1);
    }

    @Test
    void herDataExport_listsTheCommentsSheLiked() throws Exception {
        UserAccount ana = testData.createUser();
        String post = profilePost(ana);
        String comment = comment(ana, post, "hola");
        likeComment(ana, post, comment).andExpect(status().isOk());

        JsonNode export = objectMapper.readTree(mockMvc.perform(get("/api/users/me/export").with(auth.bearer(ana)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertThat(export.get("commentLikes")).hasSize(1);
        assertThat(export.get("commentLikes").get(0).get("commentId").asText()).isEqualTo(comment);
        assertThat(export.get("commentLikes").get(0).get("postId").asText()).isEqualTo(post);
    }

    // ---------------------------------------------------------------- helpers

    private int rows(String commentPublicId) {
        return jdbc.queryForObject("SELECT count(*) FROM post_comment_likes l JOIN post_comments c ON c.id = l.comment_id "
                + "WHERE c.public_id = ?::uuid", Integer.class, commentPublicId);
    }

    private String profilePost(UserAccount user) throws Exception {
        return create(user, null);
    }

    private String communityPost(UserAccount user, Community community) throws Exception {
        return create(user, community.getSlug());
    }

    private String create(UserAccount user, String communitySlug) throws Exception {
        Map<String, Object> request = new HashMap<>();
        request.put("communitySlug", communitySlug);
        request.put("body", "salida");
        return body(mockMvc.perform(post("/api/posts").with(auth.bearer(user)).contentType(MediaType.APPLICATION_JSON)
                .content(json(request))).andExpect(status().isCreated())).get("id").asText();
    }

    private String comment(UserAccount user, String post, String text) throws Exception {
        return body(mockMvc.perform(post("/api/posts/" + post + "/comments").with(auth.bearer(user))
                .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("body", text)))).andExpect(status().isCreated()))
                .get("id").asText();
    }

    private JsonNode firstComment(UserAccount viewer, String post) throws Exception {
        return body(mockMvc.perform(get("/api/posts/" + post + "/comments").with(auth.bearer(viewer))).andExpect(status().isOk()))
                .get("items").get(0);
    }

    private ResultActions likeComment(UserAccount user, String post, String comment) throws Exception {
        return mockMvc.perform(put("/api/posts/" + post + "/comments/" + comment + "/like").with(auth.bearer(user)));
    }

    private ResultActions unlikeComment(UserAccount user, String post, String comment) throws Exception {
        return mockMvc.perform(delete("/api/posts/" + post + "/comments/" + comment + "/like").with(auth.bearer(user)));
    }

    private JsonNode body(ResultActions result) throws Exception {
        return objectMapper.readTree(result.andReturn().getResponse().getContentAsString());
    }
}
