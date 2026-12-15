package io.github.yagogefaell.asaltamontes.recommendation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import io.github.yagogefaell.asaltamontes.community.domain.Community;
import io.github.yagogefaell.asaltamontes.event.domain.EventType;
import io.github.yagogefaell.asaltamontes.event.domain.EventVisibility;
import io.github.yagogefaell.asaltamontes.event.dto.CreateEventDto;
import io.github.yagogefaell.asaltamontes.event.service.EventService;
import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;

/**
 * T32g: what she does weighs in the communities recommended to her: the communities of the quedadas she goes to, the
 * ones that run her kind and level of quedada, and the Verificada seal. Two communities alike in everything else.
 */
class CommunityRecommendationBehaviourIT extends AbstractIntegrationTest {

    @Autowired private JdbcTemplate jdbc;
    @Autowired private EventService eventService;
    @Autowired private CommunityRecommendationRepository repository;

    @Test
    void aCommunityWhoseQuedadaSheGoesTo_comesBeforeAnEqualOne() throws Exception {
        UserAccount me = testData.createUser();
        UserAccount owner = testData.createUser();
        Community went = testData.createCommunity(owner);
        Community other = testData.createCommunity(testData.createUser());
        UUID event = publicEventOf(went, owner, EventType.TRAINING);
        mockMvc.perform(post("/api/events/" + event + "/join").with(auth.bearer(me))).andExpect(status().is2xxSuccessful());

        // went to one of its quedadas: 20/3 ≈ 6.7, plus the kind of quedada she does: 10 (D-045: full weight now)
        assertThat(score(me, went) - score(me, other)).isGreaterThanOrEqualTo(1600);
    }

    @Test
    void theVerificadaSeal_isABonus() {
        UserAccount me = testData.createUser();
        Community verified = testData.createCommunity(testData.createUser());
        Community plain = testData.createCommunity(testData.createUser());
        jdbc.update("UPDATE communities SET verified_at = now() WHERE id = ?", verified.getId());

        assertThat(score(me, verified) - score(me, plain)).isEqualTo(500);
    }

    @Test
    void theLevelNoLongerCounts_D045() throws Exception {
        UserAccount me = testData.createUser();
        jdbc.update("UPDATE user_profiles SET running_level = 'HALF_PLUS' WHERE user_id = ?", me.getId());
        UserAccount owner = testData.createUser();
        Community advanced = testData.createCommunity(owner);
        Community other = testData.createCommunity(testData.createUser());
        UUID event = publicEventOf(advanced, owner, EventType.RACE);
        jdbc.update("UPDATE events SET level = 'ADVANCED' WHERE public_id = ?", event);

        // D-045: the level columns stay in the database but no longer score
        assertThat(score(me, advanced) - score(me, other)).isZero();
    }

    private UUID publicEventOf(Community community, UserAccount owner, EventType type) {
        return eventService.create(io.github.yagogefaell.asaltamontes.support.TestDataFactory.publishable(new CreateEventDto(testData.uniqueName("Quedada"), null, type,
                Instant.now().plus(3, ChronoUnit.DAYS), null, "Europe/Madrid", null, null, null, null, null, null, null, EventVisibility.PUBLIC, community.getPublicId())), owner).id();
    }

    private int score(UserAccount viewer, Community community) {
        return repository.recommend(viewer.getId(), null, 200).stream()
                .filter(s -> s.community().slug().equals(community.getSlug()))
                .map(CommunityRecommendationRepository.Scored::score).findFirst()
                .orElseThrow(() -> new AssertionError(community.getSlug() + " is not recommended"));
    }
}
