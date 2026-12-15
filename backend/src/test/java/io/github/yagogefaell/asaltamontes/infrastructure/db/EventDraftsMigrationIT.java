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

/**
 * V47 (T57b, D-052.8) over a database with data: future events without a real meeting point go back to draft. V65
 * (BUG-151) does it again for the ones published since without one.
 */
class EventDraftsMigrationIT extends AbstractIntegrationTest {

    @Test
    void v47_movesFutureEventsWithoutMeetingPointToDraft_tellsTheOrganizer_andLeavesThePastAlone() throws Exception {
        String name = "migration_event_drafts";
        try (Connection admin = DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
             Statement statement = admin.createStatement()) {
            statement.executeUpdate("DROP DATABASE IF EXISTS " + name);
            statement.executeUpdate("CREATE DATABASE " + name);
        }
        String url = POSTGRES.getJdbcUrl().replaceFirst("/[^/?]+(\\?|$)", "/" + name + "$1");
        Flyway.configure().dataSource(url, POSTGRES.getUsername(), POSTGRES.getPassword()).target("46").load().migrate();

        try (Connection connection = DriverManager.getConnection(url, POSTGRES.getUsername(), POSTGRES.getPassword());
             Statement statement = connection.createStatement()) {
            statement.executeUpdate("""
                    INSERT INTO users (id, username, email, role, is_verified, created_at) VALUES
                        (1, 'ana', 'a@test.local', 'USER', true, now()),
                        (2, 'bea', 'b@test.local', 'USER', true, now())
                    """);
            statement.executeUpdate("""
                    INSERT INTO events (id, public_id, title, type, status, starts_at, timezone, meeting_point_name, latitude, longitude, level, visibility, organizer_id, created_at) VALUES
                        (1, '30000000-0000-7000-8000-000000000001', 'Sin punto',   'MEETUP', 'SCHEDULED', now() + interval '3 days', 'Europe/Madrid', NULL,           NULL, NULL, NULL, 'PUBLIC', 1, now()),
                        (2, '30000000-0000-7000-8000-000000000002', 'Por definir', 'MEETUP', 'SCHEDULED', now() + interval '3 days', 'Europe/Madrid', ' Por Definir ', 42.2, -8.7, 'BEGINNER', 'PUBLIC', 2, now()),
                        (3, '30000000-0000-7000-8000-000000000003', 'Completa',    'MEETUP', 'SCHEDULED', now() + interval '3 days', 'Europe/Madrid', 'Castrelos',    42.2, -8.7, NULL, 'PUBLIC', 1, now()),
                        (4, '30000000-0000-7000-8000-000000000004', 'Pasada',      'MEETUP', 'SCHEDULED', now() - interval '3 days', 'Europe/Madrid', NULL,           NULL, NULL, NULL, 'PUBLIC', 1, now()),
                        (5, '30000000-0000-7000-8000-000000000005', 'Cancelada',   'MEETUP', 'CANCELLED', now() + interval '3 days', 'Europe/Madrid', NULL,           NULL, NULL, NULL, 'PUBLIC', 1, now())
                    """);

            Flyway.configure().dataSource(url, POSTGRES.getUsername(), POSTGRES.getPassword()).load().migrate();

            assertThat(single(statement, "SELECT string_agg(status, ',' ORDER BY id) FROM events"))
                    .isEqualTo("DRAFT,DRAFT,SCHEDULED,SCHEDULED,CANCELLED");
            // One notice per event moved, to its organizer, pointing at the event
            assertThat(single(statement, """
                    SELECT string_agg(recipient_id || ':' || target_ref || ':' || (payload->>'title'), ',' ORDER BY target_ref)
                    FROM notifications WHERE type = 'EVENT_MOVED_TO_DRAFT' AND target_type = 'EVENT'
                    """)).isEqualTo("1:30000000-0000-7000-8000-000000000001:Sin punto,2:30000000-0000-7000-8000-000000000002:Por definir");
            assertThat(single(statement, "SELECT payload->>'startsAt' FROM notifications WHERE recipient_id = 1"))
                    .matches("\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}Z");
            // The future one still published gets «todos los niveles»; drafts and past ones keep theirs
            assertThat(single(statement, "SELECT string_agg(coalesce(level, '-'), ',' ORDER BY id) FROM events"))
                    .isEqualTo("-,BEGINNER,ALL,-,-");
            assertThatThrownBy(() -> statement.executeUpdate("UPDATE events SET status = 'FINISHED' WHERE id = 3"))
                    .isInstanceOf(SQLException.class);
        }
    }

    @Test
    void v65_movesAgainTheFutureOnesPublishedWithoutMeetingPoint() throws Exception {
        String url = freshDatabase("migration_event_drafts_again");
        Flyway.configure().dataSource(url, POSTGRES.getUsername(), POSTGRES.getPassword()).target("64").load().migrate();

        try (Connection connection = DriverManager.getConnection(url, POSTGRES.getUsername(), POSTGRES.getPassword());
             Statement statement = connection.createStatement()) {
            statement.executeUpdate("""
                    INSERT INTO users (id, username, email, role, is_verified, created_at) VALUES
                        (1, 'ana', 'a@test.local', 'USER', true, now())
                    """);
            statement.executeUpdate("""
                    INSERT INTO events (id, public_id, title, type, status, starts_at, timezone, meeting_point_name, latitude, longitude, visibility, organizer_id, created_at) VALUES
                        (1, '30000000-0000-7000-8000-000000000011', 'Sin punto', 'MEETUP', 'SCHEDULED', now() + interval '3 days', 'Europe/Madrid', 'Coruxo',    NULL, NULL, 'PUBLIC', 1, now()),
                        (2, '30000000-0000-7000-8000-000000000012', 'Con punto', 'MEETUP', 'SCHEDULED', now() + interval '3 days', 'Europe/Madrid', 'Coruxo',    42.2, -8.7, 'PUBLIC', 1, now()),
                        (3, '30000000-0000-7000-8000-000000000013', 'Pasada',    'MEETUP', 'SCHEDULED', now() - interval '3 days', 'Europe/Madrid', NULL,        NULL, NULL, 'PUBLIC', 1, now()),
                        (4, '30000000-0000-7000-8000-000000000014', 'Borrador',  'MEETUP', 'DRAFT',     now() + interval '3 days', 'Europe/Madrid', NULL,        NULL, NULL, 'PUBLIC', 1, now())
                    """);

            Flyway.configure().dataSource(url, POSTGRES.getUsername(), POSTGRES.getPassword()).load().migrate();

            assertThat(single(statement, "SELECT string_agg(status, ',' ORDER BY id) FROM events"))
                    .isEqualTo("DRAFT,SCHEDULED,SCHEDULED,DRAFT");
            assertThat(single(statement, """
                    SELECT string_agg(recipient_id || ':' || target_ref, ',') FROM notifications WHERE type = 'EVENT_MOVED_TO_DRAFT'
                    """)).isEqualTo("1:30000000-0000-7000-8000-000000000011");
        }
    }

    private static String freshDatabase(String name) throws SQLException {
        try (Connection admin = DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
             Statement statement = admin.createStatement()) {
            statement.executeUpdate("DROP DATABASE IF EXISTS " + name);
            statement.executeUpdate("CREATE DATABASE " + name);
        }
        return POSTGRES.getJdbcUrl().replaceFirst("/[^/?]+(\\?|$)", "/" + name + "$1");
    }

    private static String single(Statement statement, String sql) throws Exception {
        try (ResultSet rs = statement.executeQuery(sql)) {
            rs.next();
            return rs.getString(1);
        }
    }
}
