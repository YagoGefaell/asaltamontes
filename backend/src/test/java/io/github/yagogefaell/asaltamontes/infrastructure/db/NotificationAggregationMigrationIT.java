package io.github.yagogefaell.asaltamontes.infrastructure.db;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;

import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;

/** V34 folds the unread notifications that already exist into groups (T40c), over a database with data. */
class NotificationAggregationMigrationIT extends AbstractIntegrationTest {

    @Test
    void v34_foldsUnreadRepeats_keepsTheRest_andAddsTheGroupIndex() throws Exception {
        String name = "migration_notification_groups";
        try (Connection admin = DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
             Statement statement = admin.createStatement()) {
            statement.executeUpdate("DROP DATABASE IF EXISTS " + name);
            statement.executeUpdate("CREATE DATABASE " + name);
        }
        String url = POSTGRES.getJdbcUrl().replaceFirst("/[^/?]+(\\?|$)", "/" + name + "$1");
        Flyway.configure().dataSource(url, POSTGRES.getUsername(), POSTGRES.getPassword()).target("33").load().migrate();

        try (Connection connection = DriverManager.getConnection(url, POSTGRES.getUsername(), POSTGRES.getPassword());
             Statement statement = connection.createStatement()) {
            statement.executeUpdate("""
                    INSERT INTO users (id, username, email, role, is_verified, created_at) VALUES
                        (1, 'org', 'o@test.local', 'USER', false, now()),
                        (2, 'ana', 'a@test.local', 'USER', false, now()),
                        (3, 'bea', 'b@test.local', 'USER', false, now()),
                        (4, 'cris', 'c@test.local', 'USER', false, now()),
                        (5, 'dora', 'd@test.local', 'USER', false, now())
                    """);
            // Event E1: four unread joins (ids 1-4, oldest first); E2: one unread; E3: one read and one unread
            statement.executeUpdate("""
                    INSERT INTO notifications (id, public_id, recipient_id, actor_id, type, target_type, target_ref, payload, read_at, created_at) VALUES
                        (1, '10000000-0000-7000-8000-000000000001', 1, 2, 'EVENT_JOINED', 'EVENT', 'E1', '{"title":"Uno"}', NULL, now() - interval '4 hours'),
                        (2, '10000000-0000-7000-8000-000000000002', 1, 3, 'EVENT_JOINED', 'EVENT', 'E1', '{"title":"Uno"}', NULL, now() - interval '3 hours'),
                        (3, '10000000-0000-7000-8000-000000000003', 1, 4, 'EVENT_JOINED', 'EVENT', 'E1', '{"title":"Uno"}', NULL, now() - interval '2 hours'),
                        (4, '10000000-0000-7000-8000-000000000004', 1, 5, 'EVENT_JOINED', 'EVENT', 'E1', '{"title":"Uno"}', NULL, now() - interval '1 hour'),
                        (5, '10000000-0000-7000-8000-000000000005', 1, 2, 'EVENT_JOINED', 'EVENT', 'E2', '{"title":"Dos"}', NULL, now()),
                        (6, '10000000-0000-7000-8000-000000000006', 1, 2, 'EVENT_JOINED', 'EVENT', 'E3', '{}', now(), now() - interval '5 hours'),
                        (7, '10000000-0000-7000-8000-000000000007', 1, 3, 'EVENT_JOINED', 'EVENT', 'E3', '{}', NULL, now() - interval '5 hours'),
                        (8, '10000000-0000-7000-8000-000000000008', 1, 2, 'NEW_FOLLOWER', 'USER', 'ana', '{}', NULL, now() - interval '2 hours'),
                        (9, '10000000-0000-7000-8000-000000000009', 1, 3, 'NEW_FOLLOWER', 'USER', 'bea', '{}', NULL, now() - interval '1 hour'),
                        (10, '10000000-0000-7000-8000-000000000010', 1, 2, 'EVENT_UPDATED', 'EVENT', 'E1', '{}', NULL, now()),
                        (11, '10000000-0000-7000-8000-000000000011', 1, 3, 'EVENT_UPDATED', 'EVENT', 'E1', '{}', NULL, now()),
                        (12, '10000000-0000-7000-8000-000000000012', 2, 3, 'NEW_FOLLOWER', 'USER', 'bea', '{}', NULL, now())
                    """);

            Flyway.configure().dataSource(url, POSTGRES.getUsername(), POSTGRES.getPassword()).load().migrate();

            // E1 folded into the newest (id 4): 4 people, the latest 3 (dora, cris, bea) newest first
            assertThat(single(statement, "SELECT actor_count FROM notifications WHERE id = 4")).isEqualTo("4");
            assertThat(single(statement, "SELECT payload->>'title' || '|' || (payload->'recentActorIds')::text FROM notifications WHERE id = 4"))
                    .isEqualTo("Uno|[5, 4, 3]");
            assertThat(single(statement, "SELECT string_agg(id::text, ',' ORDER BY id) FROM notifications WHERE target_ref = 'E1' AND type = 'EVENT_JOINED'"))
                    .isEqualTo("4");
            // A single unread one keeps its row, count 1 and itself as the latest actor
            assertThat(single(statement, "SELECT actor_count || '|' || (payload->'recentActorIds')::text FROM notifications WHERE id = 5")).isEqualTo("1|[2]");
            // A read one is left alone, and a new unread one does not fold into it
            assertThat(single(statement, "SELECT actor_count || '|' || (payload ? 'recentActorIds') FROM notifications WHERE id = 6")).isEqualTo("1|false");
            assertThat(single(statement, "SELECT actor_count FROM notifications WHERE id = 7")).isEqualTo("1");
            // Unread followers fold into the recipient's own followers (target = her username)
            assertThat(single(statement, "SELECT count(*) FROM notifications WHERE recipient_id = 1 AND type = 'NEW_FOLLOWER'")).isEqualTo("1");
            assertThat(single(statement, "SELECT target_ref || '|' || actor_count || '|' || (payload->'recentActorIds')::text FROM notifications WHERE id = 9"))
                    .isEqualTo("org|2|[3, 2]");
            // Other types are not touched
            assertThat(single(statement, "SELECT count(*) FROM notifications WHERE type = 'EVENT_UPDATED'")).isEqualTo("2");
            assertThat(single(statement, "SELECT count(*) FROM notifications")).isEqualTo("8");

            // From now on there is one unread per (recipient, type, target)
            assertThatThrownBy(() -> statement.executeUpdate("""
                    INSERT INTO notifications (public_id, recipient_id, actor_id, type, target_type, target_ref, payload)
                    VALUES ('10000000-0000-7000-8000-000000000099', 1, 2, 'EVENT_JOINED', 'EVENT', 'E1', '{}')
                    """)).isInstanceOf(SQLException.class);
            assertThat(single(statement, "SELECT count(*) FROM pg_indexes WHERE tablename = 'notifications' AND indexname IN "
                    + "('uk_notifications_new_follower_unread','uk_notifications_event_joined_unread','uk_notifications_join_request_unread','uk_notifications_post_comment_unread')"))
                    .isEqualTo("0");
        }
    }

    private static String single(Statement statement, String sql) throws Exception {
        try (ResultSet rs = statement.executeQuery(sql)) {
            assertThat(rs.next()).isTrue();
            return rs.getString(1);
        }
    }
}
