package io.github.yagogefaell.asaltamontes.user.controller;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import io.github.yagogefaell.asaltamontes.community.domain.Community;
import io.github.yagogefaell.asaltamontes.event.domain.EventType;
import io.github.yagogefaell.asaltamontes.event.domain.EventVisibility;
import io.github.yagogefaell.asaltamontes.event.dto.CreateEventDto;
import io.github.yagogefaell.asaltamontes.event.service.EventService;
import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import io.github.yagogefaell.asaltamontes.user.repository.UserAccountRepository;

/**
 * BUG-88: accounts pending deletion or suspended right now do not show up in the public listings (search, recommendations,
 * community members, followers/following, event attendees, follow requests). A suspension that already ended does not hide anyone.
 */
class InactiveAccountsInListsIT extends AbstractIntegrationTest {

    @Autowired private UserAccountRepository users;
    @Autowired private EventService eventService;

    private void update(UserAccount u, java.util.function.Consumer<UserAccount> change) {
        UserAccount fresh = users.findById(u.getId()).orElseThrow();
        change.accept(fresh);
        users.saveAndFlush(fresh);
    }

    @Test
    void inactiveAccountsAreHiddenFromEveryPublicListing() throws Exception {
        String tag = UUID.randomUUID().toString().substring(0, 6);
        UserAccount ana = testData.createUser("ana" + tag);
        UserAccount friend = testData.createUser("friend" + tag);
        UserAccount pending = testData.createUser("pending" + tag);
        UserAccount suspended = testData.createUser("suspd" + tag);
        UserAccount tempSuspended = testData.createUser("tempsus" + tag);
        UserAccount expired = testData.createUser("expired" + tag);
        UserAccount[] all = {pending, suspended, tempSuspended, expired};
        UserAccount privateOwner = testData.createPrivateUser("priv" + tag);

        // Relations while everybody is still active
        Community community = testData.createCommunity(ana);
        UUID eventId = eventService.create(io.github.yagogefaell.asaltamontes.support.TestDataFactory.publishable(new CreateEventDto(testData.uniqueName("Quedada"), null, EventType.MEETUP,
                Instant.now().plus(3, ChronoUnit.DAYS), null, "Europe/Madrid", "Parking", null, null, "Vigo", null, null,
                20, EventVisibility.PUBLIC, null)), ana).id();
        mockMvc.perform(post("/api/users/follow/" + friend.getUsername()).with(auth.bearer(ana))).andExpect(status().isOk());
        for (UserAccount u : all) {
            mockMvc.perform(post("/api/communities/" + community.getPublicId() + "/join").with(auth.bearer(u)))
                    .andExpect(status().isCreated());
            mockMvc.perform(post("/api/events/" + eventId + "/join").with(auth.bearer(u))).andExpect(status().isOk());
            mockMvc.perform(post("/api/users/follow/" + ana.getUsername()).with(auth.bearer(u))).andExpect(status().isOk());
            mockMvc.perform(post("/api/users/follow/" + friend.getUsername()).with(auth.bearer(u))).andExpect(status().isOk());
            mockMvc.perform(post("/api/users/follow/" + privateOwner.getUsername()).with(auth.bearer(u)))
                    .andExpect(status().isAccepted());
        }
        mockMvc.perform(post("/api/users/follow/" + ana.getUsername()).with(auth.bearer(friend))).andExpect(status().isOk());

        update(pending, u -> u.setDeletionRequestedAt(LocalDateTime.now()));
        update(suspended, u -> u.setSuspendedPermanently(true));
        update(tempSuspended, u -> u.setSuspendedUntil(LocalDateTime.now().plusDays(2)));
        update(expired, u -> u.setSuspendedUntil(LocalDateTime.now().minusDays(1)));

        // Only the account whose suspension ended stays visible
        String visible = expired.getUsername();

        mockMvc.perform(get("/api/users/search").param("query", tag).param("size", "50").with(auth.bearer(ana)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].username", containsInAnyOrder(
                        friend.getUsername(), visible, privateOwner.getUsername())));
        mockMvc.perform(get("/api/users/search").param("size", "200").with(auth.bearer(ana)))
                .andExpect(jsonPath("$.content[?(@.username=='" + pending.getUsername() + "')]").isEmpty())
                .andExpect(jsonPath("$.content[?(@.username=='" + suspended.getUsername() + "')]").isEmpty())
                .andExpect(jsonPath("$.content[?(@.username=='" + tempSuspended.getUsername() + "')]").isEmpty());

        mockMvc.perform(get("/api/recommendations/users").param("limit", "30").with(auth.bearer(ana)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[?(@.username=='" + pending.getUsername() + "')]").isEmpty())
                .andExpect(jsonPath("$.items[?(@.username=='" + suspended.getUsername() + "')]").isEmpty())
                .andExpect(jsonPath("$.items[?(@.username=='" + tempSuspended.getUsername() + "')]").isEmpty())
                .andExpect(jsonPath("$.items[?(@.username=='" + visible + "')]").isNotEmpty());

        mockMvc.perform(get("/api/communities/" + community.getPublicId() + "/members").param("size", "50").with(auth.bearer(ana)))
                .andExpect(jsonPath("$.content[*].username", contains(visible)))
                .andExpect(jsonPath("$.totalElements").value(1));

        mockMvc.perform(get("/api/users/followers/" + ana.getUsername()).with(auth.bearer(friend)))
                .andExpect(jsonPath("$.content[*].username", contains(visible, friend.getUsername())))
                .andExpect(jsonPath("$.totalElements").value(2));
        mockMvc.perform(get("/api/users/followers/" + friend.getUsername()).with(auth.bearer(friend)))
                .andExpect(jsonPath("$.content[*].username", contains(ana.getUsername(), visible)))
                .andExpect(jsonPath("$.totalElements").value(2));

        mockMvc.perform(get("/api/events/" + eventId + "/attendees").with(auth.bearer(friend)))
                .andExpect(jsonPath("$.content[*].username", containsInAnyOrder(ana.getUsername(), visible)))
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.totalElements").value(2));

        mockMvc.perform(get("/api/users/me/follow-requests").with(auth.bearer(privateOwner)))
                .andExpect(jsonPath("$.content[*].username", contains(visible)))
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.totalElements").value(1));
        // A never-suspended account (suspendedUntil null, not permanent) stays in the lists
        mockMvc.perform(get("/api/users/followers/" + ana.getUsername()).with(auth.bearer(friend)))
                .andExpect(jsonPath("$.content[*].username", org.hamcrest.Matchers.hasItem(friend.getUsername())));
    }
}
