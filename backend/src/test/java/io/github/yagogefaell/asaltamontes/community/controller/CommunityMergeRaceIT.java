package io.github.yagogefaell.asaltamontes.community.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import javax.sql.DataSource;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.RequestBuilder;

import io.github.yagogefaell.asaltamontes.community.domain.Community;
import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;

/**
 * BUG-161: joining, asking to join, posting on the Wall or asking for the seal while the community is being merged or
 * deleted. The merge (or the delete) is held open on its row; the request must wait for it and, once it commits, get
 * the 404 of a missing community, leaving nothing in the empty one.
 */
class CommunityMergeRaceIT extends AbstractIntegrationTest {

    @Autowired private JdbcTemplate jdbc;
    @Autowired private DataSource dataSource;

    private ExecutorService pool;

    @BeforeEach
    void startPool() {
        pool = Executors.newSingleThreadExecutor();
    }

    @AfterEach
    void stopPool() {
        pool.shutdownNow();
    }

    @Test
    void joiningWhileItIsMerged_waits_andLeavesNoMemberInTheAbsorbedOne() throws Exception {
        Community keep = testData.createCommunity(testData.createUser());
        Community from = testData.createCommunity(testData.createUser());
        UserAccount runner = testData.createUser();

        int status = duringMerge(keep, from, post("/api/communities/" + from.getPublicId() + "/join").with(auth.bearer(runner)));

        assertThat(status).isEqualTo(404);
        // Its owner is still there: the real merge moves her with everything else before committing
        assertThat(jdbc.queryForObject("SELECT count(*) FROM community_members WHERE community_id = ? AND user_account_id = ?",
                Integer.class, from.getId(), runner.getId())).isZero();
    }

    @Test
    void askingToJoinAPrivateOneWhileItIsMerged_waits_andLeavesNoRequestInTheAbsorbedOne() throws Exception {
        Community keep = testData.createCommunity(testData.createUser());
        Community from = testData.createCommunity(testData.createUser());
        jdbc.update("UPDATE communities SET visibility = 'PRIVATE' WHERE id IN (?, ?)", keep.getId(), from.getId());
        UserAccount runner = testData.createUser();

        int status = duringMerge(keep, from, post("/api/communities/" + from.getPublicId() + "/join").with(auth.bearer(runner)));

        assertThat(status).isEqualTo(404);
        assertThat(count("community_join_requests", "community_id", from)).isZero();
    }

    @Test
    void postingOnTheWallWhileItIsMerged_waits_andLeavesNoPostInTheAbsorbedOne() throws Exception {
        Community keep = testData.createCommunity(testData.createUser());
        UserAccount owner = testData.createUser();
        Community from = testData.createCommunity(owner);

        int status = duringMerge(keep, from, postOnTheWall(owner, from));

        assertThat(status).isEqualTo(404);
        assertThat(count("posts", "community_id", from)).isZero();
    }

    @Test
    void postingOnTheWallWhileItIsDeleted_waits_andGets404() throws Exception {
        UserAccount owner = testData.createUser();
        Community community = testData.createCommunity(owner);

        int status = holding(community, "UPDATE communities SET deleted_at = now() WHERE id = ?", postOnTheWall(owner, community));

        assertThat(status).isEqualTo(404);
        assertThat(count("posts", "community_id", community)).isZero();
    }

    @Test
    void askingForTheSealWhileItIsMerged_waits_andLeavesNoRequestInTheAbsorbedOne() throws Exception {
        Community keep = testData.createCommunity(testData.createUser());
        UserAccount owner = testData.createUser();
        Community from = testData.createCommunity(owner);

        int status = duringMerge(keep, from, post("/api/communities/" + from.getSlug() + "/verification-request")
                .with(auth.bearer(owner)).contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"club\"}"));

        assertThat(status).isEqualTo(404);
        assertThat(count("community_verification_requests", "community_id", from)).isZero();
    }

    // ---- helpers ----

    private RequestBuilder postOnTheWall(UserAccount author, Community community) throws Exception {
        return post("/api/posts").with(auth.bearer(author)).contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("body", "Salida del domingo", "communitySlug", community.getSlug())));
    }

    /** The merge marks the absorbed row first, under its lock, and moves everything else before committing. */
    private int duringMerge(Community keep, Community from, RequestBuilder request) throws Exception {
        return holding(from, "UPDATE communities SET merged_into_id = " + keep.getId() + " WHERE id = ?", request);
    }

    /**
     * Runs {@code change} on the community's row in a transaction left open, sends the request, waits until it is
     * blocked on that row, commits, and returns the status the request got.
     */
    private int holding(Community community, String change, RequestBuilder request) throws Exception {
        try (Connection connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try (PreparedStatement statement = connection.prepareStatement(change)) {
                statement.setLong(1, community.getId());
                statement.executeUpdate();
            }
            Future<Integer> status = pool.submit(() -> mockMvc.perform(request).andReturn().getResponse().getStatus());
            await().atMost(Duration.ofSeconds(10)).until(() -> status.isDone() || waitingOnALock());
            assertThat(status.isDone()).as("the request must wait for the merge or the delete").isFalse();
            connection.commit();
            return status.get(10, TimeUnit.SECONDS);
        }
    }

    private boolean waitingOnALock() {
        return jdbc.queryForObject("""
                SELECT count(*) > 0 FROM pg_stat_activity
                WHERE datname = current_database() AND wait_event_type = 'Lock' AND query ILIKE '%communities%'
                """, Boolean.class);
    }

    private int count(String table, String column, Community community) {
        return jdbc.queryForObject("SELECT count(*) FROM " + table + " WHERE " + column + " = ?", Integer.class, community.getId());
    }
}
