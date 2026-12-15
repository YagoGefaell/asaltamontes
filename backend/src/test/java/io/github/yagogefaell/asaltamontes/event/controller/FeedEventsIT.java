package io.github.yagogefaell.asaltamontes.event.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;

import com.fasterxml.jackson.databind.JsonNode;

import io.github.yagogefaell.asaltamontes.community.domain.Community;
import io.github.yagogefaell.asaltamontes.community.service.CommunityModerationService;
import io.github.yagogefaell.asaltamontes.community.service.CommunityService;
import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import io.github.yagogefaell.asaltamontes.user.service.BlockService;

/** T59c (V-2): the event cards of the home feed, paged with the posts, and «Mañana» the day before. */
class FeedEventsIT extends AbstractIntegrationTest {

    private static final ZoneId MADRID = ZoneId.of("Europe/Madrid");

    @Autowired private JdbcTemplate jdbc;
    @Autowired private CommunityService communityService;
    @Autowired private CommunityModerationService moderationService;
    @Autowired private BlockService blockService;

    @Test
    void theEventsOfHerCommunitiesAndOfWhoSheFollows_areInTheFeed_andNothingElse() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount owner = testData.createUser();
        Community mine = testData.createCommunity(owner);
        communityService.joinCommunity(mine.getPublicId(), ana);
        UserAccount friend = testData.createUser();
        follow(ana, friend);
        UserAccount stranger = testData.createUser();
        Community notMine = testData.createCommunity(stranger);

        UUID ofCommunity = create(owner, inCommunity(event("De mi comunidad", 3), mine, "COMMUNITY"));
        UUID ofFriend = create(friend, event("De mi amiga", 4));
        create(stranger, event("De una desconocida", 2));
        create(stranger, inCommunity(event("De otra comunidad", 2), notMine, "PUBLIC"));
        Map<String, Object> draft = event("Borrador", 2);
        draft.put("publish", false);
        create(friend, draft);
        UUID cancelled = create(friend, event("Cancelada", 2));
        mockMvc.perform(post("/api/events/" + cancelled + "/cancel").with(auth.bearer(friend))).andExpect(status().isOk());
        UUID finished = create(friend, event("Terminada", 2));
        jdbc.update("UPDATE events SET starts_at = now() - interval '2 days', ends_at = now() - interval '1 day' WHERE public_id = ?",
                finished);
        // A friends-only one of somebody she follows who does not follow her back: not hers to see (T72)
        Map<String, Object> friendsOnly = event("Solo amigas", 2);
        friendsOnly.put("visibility", "FRIENDS");
        create(friend, friendsOnly);

        JsonNode page = feed(ana, null);
        assertThat(eventIds(page)).containsExactlyInAnyOrder(ofCommunity.toString(), ofFriend.toString());
        // Newest published first
        assertThat(eventIds(page).get(0)).isEqualTo(ofFriend.toString());
        assertThat(page.get("events").get(0).get("kind").asText()).isEqualTo("PUBLISHED");
        assertThat(page.get("events").get(0).get("event").get("title").asText()).isEqualTo("De mi amiga");
        assertThat(page.get("events").get(0).get("event").get("attendeePreview").isArray()).isTrue();
    }

    @Test
    void blocksBansAndAccountsBeingDeleted_takeTheCardsAway() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount owner = testData.createUser();
        Community community = testData.createCommunity(owner);
        communityService.joinCommunity(community.getPublicId(), ana);
        UUID ofCommunity = create(owner, inCommunity(event("De la comunidad", 3), community, "PUBLIC"));
        UserAccount blocked = testData.createUser();
        follow(ana, blocked);
        UUID ofBlocked = create(blocked, event("De una bloqueada", 3));
        UserAccount leaving = testData.createUser();
        follow(ana, leaving);
        UUID ofLeaving = create(leaving, event("De una que se va", 3));

        assertThat(eventIds(feed(ana, null)))
                .containsExactlyInAnyOrder(ofCommunity.toString(), ofBlocked.toString(), ofLeaving.toString());

        blockService.block(ana.getId(), blocked.getUsername());
        jdbc.update("UPDATE users SET deletion_requested_at = now() WHERE id = ?", leaving.getId());
        moderationService.ban(community.getPublicId(), ana.getUsername(), "spam", owner);
        assertThat(eventIds(feed(ana, null))).isEmpty();
    }

    @Test
    void aDraftPublishedLater_takesTheMomentItWasPublished() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount friend = testData.createUser();
        follow(ana, friend);
        Map<String, Object> draft = event("Borrador", 5);
        draft.put("publish", false);
        UUID id = create(friend, draft);
        jdbc.update("UPDATE events SET created_at = now() - interval '3 days' WHERE public_id = ?", id);
        Instant before = Instant.now();
        mockMvc.perform(post("/api/events/" + id + "/publish").with(auth.bearer(friend))).andExpect(status().isOk());

        JsonNode card = feed(ana, null).get("events").get(0);
        assertThat(card.get("event").get("id").asText()).isEqualTo(id.toString());
        assertThat(Instant.parse(card.get("at").asText())).isAfterOrEqualTo(before.truncatedTo(ChronoUnit.MILLIS));
    }

    @Test
    void theCardsArePagedWithThePosts_eachOneInExactlyOnePage() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount friend = testData.createUser();
        follow(ana, friend);
        Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        // Posts 1, 3 and 5 hours ago; events published 0.5, 2, 4 and 6 hours ago
        List<String> posts = new ArrayList<>();
        for (int hours : new int[] {1, 3, 5}) {
            String id = publishPost(friend, "hace " + hours + " h");
            // posts.created_at is a UTC timestamp without zone
            jdbc.update("UPDATE posts SET created_at = ? WHERE public_id = ?::uuid",
                    LocalDateTime.ofInstant(now.minus(Duration.ofHours(hours)), ZoneOffset.UTC), id);
            posts.add(id);
        }
        List<String> events = new ArrayList<>();
        for (int minutes : new int[] {30, 120, 240, 360}) {
            UUID id = create(friend, event("Hace " + minutes + " min", 5));
            jdbc.update("UPDATE events SET published_at = ? WHERE public_id = ?",
                    java.sql.Timestamp.from(now.minus(Duration.ofMinutes(minutes))), id);
            events.add(id.toString());
        }

        JsonNode first = feed(ana, null, 1);
        assertThat(postIds(first)).containsExactly(posts.get(0));
        assertThat(eventIds(first)).containsExactly(events.get(0));
        JsonNode second = feed(ana, first.get("nextBefore").asText(), 1);
        assertThat(postIds(second)).containsExactly(posts.get(1));
        assertThat(eventIds(second)).containsExactly(events.get(1));
        JsonNode third = feed(ana, second.get("nextBefore").asText(), 1);
        assertThat(postIds(third)).containsExactly(posts.get(2));
        // The last page has no lower bound: what was published before the oldest post comes with it
        assertThat(third.get("nextBefore").isNull()).isTrue();
        assertThat(eventIds(third)).containsExactly(events.get(2), events.get(3));
    }

    @Test
    void withoutPosts_theCardsStillCome() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount friend = testData.createUser();
        follow(ana, friend);
        UUID id = create(friend, event("Sola", 4));

        JsonNode page = feed(ana, null);
        assertThat(page.get("items")).isEmpty();
        assertThat(eventIds(page)).containsExactly(id.toString());
        assertThat(page.get("nextBefore").isNull()).isTrue();
    }

    @Test
    void theDayBefore_itComesBackAsTomorrow_onlyIfItWasPublishedBefore() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount friend = testData.createUser();
        follow(ana, friend);
        ZonedDateTime tomorrowNoon = ZonedDateTime.now(MADRID).toLocalDate().plusDays(1).atTime(LocalTime.NOON).atZone(MADRID);
        Instant dayBefore = tomorrowNoon.toLocalDate().minusDays(1).atStartOfDay(MADRID).toInstant();

        UUID early = create(friend, startingAt("Publicada hace días", tomorrowNoon.toInstant()));
        jdbc.update("UPDATE events SET published_at = now() - interval '3 days' WHERE public_id = ?", early);
        // Published today: its own card is already the reminder
        UUID late = create(friend, startingAt("Publicada hoy", tomorrowNoon.toInstant()));
        UUID later = create(friend, event("Dentro de 3 dias", 3));
        jdbc.update("UPDATE events SET published_at = now() - interval '3 days' WHERE public_id = ?", later);

        JsonNode events = feed(ana, null).get("events");
        List<String> tomorrow = new ArrayList<>();
        List<String> published = new ArrayList<>();
        for (JsonNode card : events) {
            String id = card.get("event").get("id").asText();
            if ("TOMORROW".equals(card.get("kind").asText())) {
                tomorrow.add(id);
                assertThat(Instant.parse(card.get("at").asText())).isEqualTo(dayBefore);
            } else {
                published.add(id);
            }
        }
        assertThat(tomorrow).containsExactly(early.toString());
        assertThat(published).containsExactlyInAnyOrder(early.toString(), late.toString(), later.toString());

        // Once it has started there is no «Mañana» any more
        jdbc.update("UPDATE events SET starts_at = now() - interval '10 minutes' WHERE public_id = ?", early);
        assertThat(feed(ana, null).get("events").findValuesAsText("kind")).doesNotContain("TOMORROW");
    }

    @Test
    void aMalformedCursor_isABadRequest() throws Exception {
        UserAccount ana = testData.createUser();
        mockMvc.perform(get("/api/feed").param("before", "nope").with(auth.bearer(ana))).andExpect(status().isBadRequest());
    }

    private static Map<String, Object> event(String title, int days) {
        return startingAt(title, Instant.now().plus(Duration.ofDays(days)));
    }

    private static Map<String, Object> startingAt(String title, Instant startsAt) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("title", title);
        body.put("type", "MEETUP");
        body.put("timezone", MADRID.getId());
        body.put("startsAt", startsAt.truncatedTo(ChronoUnit.SECONDS).toString());
        body.put("meetingPointName", "Playa");
        body.put("latitude", 42.2);
        body.put("longitude", -8.7);
        body.put("distanceKm", 8);
        body.put("level", "ALL");
        body.put("terrain", "MIXED");
        body.put("publish", true);
        return body;
    }

    private static Map<String, Object> inCommunity(Map<String, Object> body, Community community, String visibility) {
        body.put("communityId", community.getPublicId());
        body.put("visibility", visibility);
        return body;
    }

    private UUID create(UserAccount user, Map<String, Object> body) throws Exception {
        String response = mockMvc.perform(post("/api/events").with(auth.bearer(user))
                        .contentType(MediaType.APPLICATION_JSON).content(json(body)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return UUID.fromString(objectMapper.readTree(response).get("id").asText());
    }

    private String publishPost(UserAccount user, String text) throws Exception {
        String response = mockMvc.perform(post("/api/posts").with(auth.bearer(user))
                        .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("body", text))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).get("id").asText();
    }

    private void follow(UserAccount follower, UserAccount followed) throws Exception {
        mockMvc.perform(post("/api/users/follow/" + followed.getUsername()).with(auth.bearer(follower)))
                .andExpect(status().is2xxSuccessful());
    }

    private JsonNode feed(UserAccount user, String before) throws Exception {
        return feed(user, before, 20);
    }

    private JsonNode feed(UserAccount user, String before, int limit) throws Exception {
        var request = get("/api/feed").param("limit", String.valueOf(limit)).with(auth.bearer(user));
        if (before != null) {
            request = request.param("before", before);
        }
        return objectMapper.readTree(mockMvc.perform(request).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
    }

    private static List<String> eventIds(JsonNode page) {
        List<String> ids = new ArrayList<>();
        page.get("events").forEach(card -> ids.add(card.get("event").get("id").asText()));
        return ids;
    }

    private static List<String> postIds(JsonNode page) {
        List<String> ids = new ArrayList<>();
        page.get("items").forEach(item -> ids.add(item.get("id").asText()));
        return ids;
    }
}
