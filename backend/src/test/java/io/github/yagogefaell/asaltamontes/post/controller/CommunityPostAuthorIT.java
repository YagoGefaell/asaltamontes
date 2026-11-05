package io.github.yagogefaell.asaltamontes.post.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;

import com.fasterxml.jackson.databind.JsonNode;

import io.github.yagogefaell.asaltamontes.community.domain.Community;
import io.github.yagogefaell.asaltamontes.media.ImageFixtures;
import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;

/**
 * T38 / D-032: a community post is signed by the community. Who wrote it reaches only the owner and the moderators of
 * that community (and the author herself), on every endpoint that returns posts; nobody else gets her username,
 * name or picture.
 */
class CommunityPostAuthorIT extends AbstractIntegrationTest {

    private static final String COMMUNITY_PICTURE = "https://cdn.example.com/communities/trail.jpg";

    @Autowired private JdbcTemplate jdbc;

    private UserAccount owner;
    private UserAccount writer;
    private UserAccount member;
    private UserAccount outsider;
    private UserAccount ownerOfAnother;
    private Community community;
    private String postId;

    @BeforeEach
    void communityWithAPostByAModerator() throws Exception {
        owner = testData.createUser();
        writer = testData.createUser();
        member = testData.createUser();
        outsider = testData.createUser();
        ownerOfAnother = testData.createUser();
        community = testData.createCommunity(owner);
        testData.createCommunity(ownerOfAnother);
        jdbc.update("UPDATE communities SET image_url = ? WHERE id = ?", COMMUNITY_PICTURE, community.getId());
        for (UserAccount u : List.of(writer, member, ownerOfAnother)) {
            mockMvc.perform(post(url("/join")).with(auth.bearer(u))).andExpect(status().isCreated());
        }
        mockMvc.perform(put(url("/members/" + writer.getUsername() + "/role")).with(auth.bearer(owner))
                .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"MODERATOR\"}")).andExpect(status().isNoContent());

        // With a photo, so it also shows up in Explore for who is not a member
        JsonNode created = body(create(writer, community.getSlug(), "Salida del sábado", List.of(upload(writer))));
        postId = created.get("id").asText();
        // The author gets her own post back signed by her
        assertThat(created.get("author").get("username").asText()).isEqualTo(writer.getUsername());
    }

    @Test
    void aPlainMember_anOutsider_andTheStaffOfAnotherCommunity_neverGetTheAuthor() throws Exception {
        for (UserAccount viewer : List.of(member, outsider, ownerOfAnother)) {
            String answer = getPost(viewer).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            JsonNode post = objectMapper.readTree(answer);
            assertThat(post.get("author").isNull()).as("author for %s", viewer.getUsername()).isTrue();
            assertThat(post.get("community").get("slug").asText()).isEqualTo(community.getSlug());
            assertThat(post.get("community").get("imageUrl").asText()).isEqualTo(COMMUNITY_PICTURE);
            // Not even somewhere else in the answer
            assertThat(answer).doesNotContain(writer.getUsername());
            assertThat(post.get("canDelete").asBoolean()).isFalse();

            JsonNode onTheWall = find(page("/api/communities/" + community.getSlug() + "/posts", viewer));
            assertThat(onTheWall.get("author").isNull()).isTrue();
        }
        // Her feed (she is a member) and Explore (who is not a member of the public community)
        assertThat(find(page("/api/feed", member)).get("author").isNull()).isTrue();
        assertThat(find(page("/api/explore/posts", outsider)).get("author").isNull()).isTrue();
    }

    @Test
    void theOwnerAndTheModerators_ofThatCommunity_getTheAuthor() throws Exception {
        for (UserAccount staff : List.of(owner, writer)) {
            JsonNode post = body(getPost(staff).andExpect(status().isOk()));
            assertThat(post.get("author").get("username").asText()).isEqualTo(writer.getUsername());
            assertThat(post.get("canDelete").asBoolean()).isTrue();
            assertThat(find(page("/api/communities/" + community.getSlug() + "/posts", staff))
                    .get("author").get("username").asText()).isEqualTo(writer.getUsername());
        }
        assertThat(find(page("/api/feed", owner)).get("author").get("username").asText()).isEqualTo(writer.getUsername());
    }

    @Test
    void aModeratorWhoIsDemoted_stopsSeeingTheAuthorsOfTheOthers() throws Exception {
        String byOwner = body(create(owner, community.getSlug(), "De la propietaria", List.of())).get("id").asText();
        assertThat(body(getPost(writer, byOwner)).get("author").get("username").asText()).isEqualTo(owner.getUsername());

        mockMvc.perform(put(url("/members/" + writer.getUsername() + "/role")).with(auth.bearer(owner))
                .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"MEMBER\"}")).andExpect(status().isNoContent());

        assertThat(body(getPost(writer, byOwner)).get("author").isNull()).isTrue();
        // Her own post still tells her it is hers
        assertThat(body(getPost(writer, postId)).get("author").get("username").asText()).isEqualTo(writer.getUsername());
    }

    @Test
    void aCommunityPost_neverShowsOnTheProfileOfItsAuthor_whileAProfilePostKeepsItsAuthor() throws Exception {
        String profilePost = body(create(writer, null, "En mi perfil", List.of())).get("id").asText();

        JsonNode profile = page("/api/users/" + writer.getUsername() + "/posts", member);
        List<String> ids = new java.util.ArrayList<>();
        profile.get("items").forEach(item -> ids.add(item.get("id").asText()));
        assertThat(ids).containsExactly(profilePost);
        assertThat(profile.get("items").get(0).get("author").get("username").asText()).isEqualTo(writer.getUsername());
        assertThat(body(mockMvc.perform(get("/api/posts/" + profilePost).with(auth.bearer(outsider))))
                .get("author").get("username").asText()).isEqualTo(writer.getUsername());
    }

    @Test
    void theCommentsOfACommunityPost_onlyCarryTheirOwnAuthors() throws Exception {
        mockMvc.perform(post("/api/posts/" + postId + "/comments").with(auth.bearer(member))
                .contentType(MediaType.APPLICATION_JSON).content("{\"body\":\"¡Allí estaré!\"}")).andExpect(status().isCreated());

        String comments = mockMvc.perform(get("/api/posts/" + postId + "/comments").with(auth.bearer(outsider)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(comments).contains(member.getUsername()).doesNotContain(writer.getUsername());
    }

    @Test
    void aBannedModerator_losesThePostsOfTheCommunity_andWithThemTheirAuthors() throws Exception {
        String byOwner = body(create(owner, community.getSlug(), "De la propietaria", List.of())).get("id").asText();
        mockMvc.perform(post(url("/members/" + writer.getUsername() + "/ban")).with(auth.bearer(owner))
                .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"Spam\"}")).andExpect(status().isNoContent());

        getPost(writer, byOwner).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/communities/" + community.getSlug() + "/posts").with(auth.bearer(writer)))
                .andExpect(status().isNotFound());
    }

    // ---------------------------------------------------------------- helpers

    private JsonNode find(JsonNode page) {
        for (JsonNode item : page.get("items")) {
            if (item.get("id").asText().equals(postId)) {
                return item;
            }
        }
        throw new AssertionError("The post is not in the page: " + page);
    }

    private JsonNode page(String path, UserAccount viewer) throws Exception {
        return body(mockMvc.perform(get(path).with(auth.bearer(viewer))).andExpect(status().isOk()));
    }

    private ResultActions getPost(UserAccount viewer) throws Exception {
        return getPost(viewer, postId);
    }

    private ResultActions getPost(UserAccount viewer, String id) throws Exception {
        return mockMvc.perform(get("/api/posts/" + id).with(auth.bearer(viewer)));
    }

    private ResultActions create(UserAccount user, String communitySlug, String text, List<UUID> media) throws Exception {
        Map<String, Object> request = new HashMap<>();
        request.put("communitySlug", communitySlug);
        request.put("body", text);
        request.put("mediaIds", media);
        return mockMvc.perform(post("/api/posts").with(auth.bearer(user))
                .contentType(MediaType.APPLICATION_JSON).content(json(request))).andExpect(status().isCreated());
    }

    private UUID upload(UserAccount user) throws Exception {
        String response = mockMvc.perform(multipart("/api/media")
                        .file(new MockMultipartFile("file", "a.jpg", "image/jpeg", ImageFixtures.jpeg(200, 150)))
                        .param("purpose", "POST_IMAGE")
                        .with(auth.bearer(user)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return UUID.fromString(objectMapper.readTree(response).get("id").asText());
    }

    private String url(String path) {
        return "/api/communities/" + community.getPublicId() + path;
    }

    private JsonNode body(ResultActions result) throws Exception {
        return objectMapper.readTree(result.andReturn().getResponse().getContentAsString());
    }
}
