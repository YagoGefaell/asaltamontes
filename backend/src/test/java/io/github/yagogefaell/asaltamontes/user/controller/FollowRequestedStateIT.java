package io.github.yagogefaell.asaltamontes.user.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import com.fasterxml.jackson.databind.JsonNode;

import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;

/**
 * BUG-102: the lists of people (search, followers, following, recommendations, the actor of a notification) tell
 * whether a profile is private and whether the viewer already asked to follow it, so every follow button can show
 * «Solicitar» / «Solicitado» like the profile does.
 */
class FollowRequestedStateIT extends AbstractIntegrationTest {

    @Test
    void searchAndFollowLists_tellAPrivateProfile_andAPendingRequest() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount secret = testData.createUser();
        UserAccount open = testData.createUser();
        setPublic(secret, false);
        // Both follow "open", so they show in each other's lists of followers of "open"
        follow(ana, open);
        follow(secret, open);

        JsonNode before = find(get("/api/users/search").param("query", secret.getUsername()), ana, secret);
        assertThat(before.get("isPrivate").asBoolean()).isTrue();
        assertThat(before.get("isFollowRequested").asBoolean()).isFalse();
        assertThat(before.get("isFollowing").asBoolean()).isFalse();

        follow(ana, secret); // a request, not a follow

        assertThat(find(get("/api/users/search").param("query", secret.getUsername()), ana, secret).get("isFollowRequested").asBoolean()).isTrue();
        JsonNode inFollowers = find(get("/api/users/followers/" + open.getUsername()), ana, secret);
        assertThat(inFollowers.get("isFollowRequested").asBoolean()).isTrue();
        assertThat(inFollowers.get("isFollowing").asBoolean()).isFalse();
        // A public profile is not private
        assertThat(find(get("/api/users/search").param("query", open.getUsername()), ana, open).get("isPrivate").asBoolean()).isFalse();

        // Withdrawing it clears it
        mockMvc.perform(delete("/api/users/follow/" + secret.getUsername()).with(auth.bearer(ana))).andExpect(status().is2xxSuccessful());
        assertThat(find(get("/api/users/search").param("query", secret.getUsername()), ana, secret).get("isFollowRequested").asBoolean()).isFalse();
    }

    @Test
    void theActorOfANewFollower_tellsWhetherFollowingBackNeedsARequest() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount secret = testData.createUser();
        setPublic(secret, false);
        follow(secret, ana); // ana is public: a follow, and she is told

        JsonNode actor = awaitNewFollower(ana);
        assertThat(actor.get("privateProfile").asBoolean()).isTrue();
        assertThat(actor.get("followRequestedByMe").asBoolean()).isFalse();
        assertThat(actor.get("followedByMe").asBoolean()).isFalse();

        follow(ana, secret);

        actor = awaitNewFollower(ana);
        assertThat(actor.get("followRequestedByMe").asBoolean()).isTrue();
        assertThat(actor.get("followedByMe").asBoolean()).isFalse();
    }

    @Test
    void theActorOfAFollowRequest_isPendingOnlyUntilItIsResolved() throws Exception {
        UserAccount secret = testData.createUser();
        setPublic(secret, false);
        UserAccount bea = testData.createUser();
        UserAccount eva = testData.createUser();
        follow(bea, secret);
        follow(eva, secret);

        assertThat(awaitActor(secret, "FOLLOW_REQUEST").get("followRequestPending").asBoolean()).isTrue();

        mockMvc.perform(post("/api/users/me/follow-requests/" + bea.getUsername() + "/approve").with(auth.bearer(secret)))
                .andExpect(status().is2xxSuccessful());
        mockMvc.perform(post("/api/users/me/follow-requests/" + eva.getUsername() + "/reject").with(auth.bearer(secret)))
                .andExpect(status().is2xxSuccessful());

        JsonNode page = objectMapper.readTree(mockMvc.perform(get("/api/notifications").with(auth.bearer(secret)))
                .andReturn().getResponse().getContentAsString());
        int seen = 0;
        for (JsonNode n : page.get("items")) {
            if (n.get("type").asText().equals("FOLLOW_REQUEST")) {
                seen++;
                assertThat(n.get("actor").get("followRequestPending").asBoolean()).isFalse();
            }
        }
        assertThat(seen).isEqualTo(2);
    }

    @Test
    void theSearchOfCommunities_tellsAPendingRequestToJoinAPrivateOne() throws Exception {
        UserAccount owner = testData.createUser();
        UserAccount ana = testData.createUser();
        io.github.yagogefaell.asaltamontes.community.domain.Community club = testData.createCommunity(owner);
        mockMvc.perform(patch("/api/communities/" + club.getPublicId()).with(auth.bearer(owner))
                .contentType(MediaType.APPLICATION_JSON).content("{\"visibility\":\"PRIVATE\"}")).andExpect(status().isOk());

        assertThat(community(ana, club.getName()).get("joinRequested").asBoolean()).isFalse();
        mockMvc.perform(post("/api/communities/" + club.getPublicId() + "/join").with(auth.bearer(ana))).andExpect(status().isAccepted());

        JsonNode found = community(ana, club.getName());
        assertThat(found.get("joinRequested").asBoolean()).isTrue();
        assertThat(found.get("role").isNull()).isTrue();
        // Only her own request: the owner sees no pending request of hers in the list
        assertThat(community(owner, club.getName()).get("joinRequested").asBoolean()).isFalse();
    }

    private JsonNode community(UserAccount viewer, String name) throws Exception {
        JsonNode page = objectMapper.readTree(mockMvc.perform(get("/api/communities").param("query", name).with(auth.bearer(viewer)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        for (JsonNode c : page.get("content")) {
            if (c.get("name").asText().equals(name)) {
                return c;
            }
        }
        throw new AssertionError(name + " is not in " + page);
    }

    // ---------------------------------------------------------------- helpers

    private JsonNode find(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request,
                          UserAccount viewer, UserAccount target) throws Exception {
        JsonNode page = objectMapper.readTree(mockMvc.perform(request.with(auth.bearer(viewer)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        for (JsonNode user : page.get("content")) {
            if (user.get("username").asText().equals(target.getUsername())) {
                return user;
            }
        }
        throw new AssertionError(target.getUsername() + " is not in " + page);
    }

    private JsonNode awaitNewFollower(UserAccount recipient) {
        return awaitActor(recipient, "NEW_FOLLOWER");
    }

    private JsonNode awaitActor(UserAccount recipient, String type) {
        JsonNode[] actor = new JsonNode[1];
        await().atMost(Duration.ofSeconds(10)).until(() -> {
            JsonNode page = objectMapper.readTree(mockMvc.perform(get("/api/notifications").with(auth.bearer(recipient)))
                    .andReturn().getResponse().getContentAsString());
            for (JsonNode n : page.get("items")) {
                if (n.get("type").asText().equals(type)) {
                    actor[0] = n.get("actor");
                    return true;
                }
            }
            return false;
        });
        return actor[0];
    }

    private void follow(UserAccount follower, UserAccount followed) throws Exception {
        mockMvc.perform(post("/api/users/follow/" + followed.getUsername()).with(auth.bearer(follower)))
                .andExpect(status().is2xxSuccessful());
    }

    private void setPublic(UserAccount user, boolean value) throws Exception {
        mockMvc.perform(patch("/api/users/me").with(auth.bearer(user)).contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("isPublicProfile", value)))).andExpect(status().isOk());
    }
}
