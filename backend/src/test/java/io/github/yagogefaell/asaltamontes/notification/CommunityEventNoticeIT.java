package io.github.yagogefaell.asaltamontes.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;

import io.github.yagogefaell.asaltamontes.community.domain.Community;
import io.github.yagogefaell.asaltamontes.event.domain.EventLevel;
import io.github.yagogefaell.asaltamontes.event.domain.EventTerrain;
import io.github.yagogefaell.asaltamontes.event.domain.EventType;
import io.github.yagogefaell.asaltamontes.event.domain.EventVisibility;
import io.github.yagogefaell.asaltamontes.event.dto.CreateEventDto;
import io.github.yagogefaell.asaltamontes.event.service.EventService;
import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;

/** T59d (V-3): when a community publishes an event in its name, its members are told. */
class CommunityEventNoticeIT extends AbstractIntegrationTest {

    @Autowired private EventService eventService;
    @Autowired private JdbcTemplate jdbc;

    @Test
    void publishingInTheNameOfTheCommunity_tellsItsMembers_butNotTheAuthorOutsidersOrTheBanned() throws Exception {
        UserAccount owner = testData.createUser();
        Community community = testData.createCommunity(owner);
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        UserAccount banned = testData.createUser();
        UserAccount outsider = testData.createUser();
        join(community, ana);
        join(community, bea);
        join(community, banned);
        jdbc.update("UPDATE community_members SET status = 'BANNED' WHERE user_account_id = ?", banned.getId());

        UUID event = hosted(community, owner, true, null);

        awaitNotices(ana, 1);
        awaitNotices(bea, 1);
        Thread.sleep(300);
        assertThat(notices(owner)).isZero();
        assertThat(notices(banned)).isZero();
        assertThat(notices(outsider)).isZero();
        assertThat(jdbc.queryForObject("""
                SELECT target_type || ':' || target_ref || ':' || (payload->>'communityName') || ':' || (payload->>'title')
                FROM notifications WHERE recipient_id = ? AND type = 'COMMUNITY_EVENT_PUBLISHED'
                """, String.class, ana.getId()))
                .isEqualTo("EVENT:" + event + ":" + community.getName() + ":Escaleras");
    }

    @Test
    void aMembersOwnEvent_orADraft_tellsNobody_untilTheDraftIsPublished() throws Exception {
        UserAccount owner = testData.createUser();
        Community community = testData.createCommunity(owner);
        UserAccount member = testData.createUser();
        UserAccount ana = testData.createUser();
        join(community, member);
        join(community, ana);

        hosted(community, member, false, null);                     // a member's own event: not announced
        UUID draft = hosted(community, owner, true, Boolean.FALSE);  // a draft of the community
        Thread.sleep(500);
        assertThat(notices(ana)).isZero();

        mockMvc.perform(post("/api/events/" + draft + "/publish").with(auth.bearer(owner))).andExpect(status().isOk());
        awaitNotices(ana, 1);
    }

    @Test
    void aCaptainsOwnEvent_isAnnounced_too_asHers() throws Exception {
        UserAccount owner = testData.createUser();
        Community community = testData.createCommunity(owner);
        UserAccount ana = testData.createUser();
        join(community, ana);

        hosted(community, owner, false, null);

        awaitNotices(ana, 1); // T75, D-077
        assertThat(jdbc.queryForObject("SELECT payload->>'hosted' FROM notifications WHERE recipient_id = ? AND type = 'COMMUNITY_EVENT_PUBLISHED'",
                String.class, ana.getId())).isEqualTo("false");
    }

    @Test
    void severalInARow_leaveOneUnreadNotice_theNewest() throws Exception {
        UserAccount owner = testData.createUser();
        Community community = testData.createCommunity(owner);
        UserAccount ana = testData.createUser();
        join(community, ana);

        hosted(community, owner, true, null);
        awaitNotices(ana, 1);
        UUID second = hosted(community, owner, true, null);
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertThat(jdbc.queryForObject(
                "SELECT target_ref FROM notifications WHERE recipient_id = ? AND type = 'COMMUNITY_EVENT_PUBLISHED'",
                String.class, ana.getId())).isEqualTo(second.toString()));
        assertThat(notices(ana)).isEqualTo(1);
    }

    @Test
    void herSwitch_andABlockWithWhoPublished_keepItAway() throws Exception {
        UserAccount owner = testData.createUser();
        Community community = testData.createCommunity(owner);
        UserAccount off = testData.createUser();
        UserAccount blocker = testData.createUser();
        UserAccount ana = testData.createUser();
        join(community, off);
        join(community, blocker);
        join(community, ana);
        mockMvc.perform(patch("/api/notifications/preferences").with(auth.bearer(off))
                .contentType(MediaType.APPLICATION_JSON).content("{\"types\":{\"COMMUNITY_EVENT_PUBLISHED\":false}}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/users/" + owner.getUsername() + "/block").with(auth.bearer(blocker)))
                .andExpect(status().is2xxSuccessful());

        hosted(community, owner, true, null);
        awaitNotices(ana, 1);
        Thread.sleep(300);
        assertThat(notices(off)).isZero();
        assertThat(notices(blocker)).isZero();
    }

    private UUID hosted(Community community, UserAccount organizer, boolean hostedByCommunity, Boolean publish) {
        return eventService.create(new CreateEventDto("Escaleras", null, EventType.MEETUP, Instant.now().plus(3, ChronoUnit.DAYS),
                null, "Europe/Madrid", "Castrelos", 42.2, -8.7, "Vigo", new BigDecimal("5"), null, null, EventVisibility.PUBLIC,
                community.getPublicId(), EventLevel.ALL, EventTerrain.MIXED, null, null, null, null, null, null,
                hostedByCommunity, publish), organizer).id();
    }

    private void join(Community community, UserAccount user) throws Exception {
        mockMvc.perform(post("/api/communities/" + community.getPublicId() + "/join").with(auth.bearer(user)))
                .andExpect(status().isCreated());
    }

    private int notices(UserAccount user) {
        return jdbc.queryForObject("SELECT count(*) FROM notifications WHERE recipient_id = ? AND type = 'COMMUNITY_EVENT_PUBLISHED'",
                Integer.class, user.getId());
    }

    private void awaitNotices(UserAccount user, int expected) {
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertThat(notices(user)).isEqualTo(expected));
    }
}
