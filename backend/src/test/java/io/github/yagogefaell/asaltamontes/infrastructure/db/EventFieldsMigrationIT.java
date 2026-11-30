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

/** V46 (T57a, D-052.2) over a database with data: levels mapped to the new scales, TRIP renamed, durations and signers. */
class EventFieldsMigrationIT extends AbstractIntegrationTest {

    @Test
    void v46_mapsLevels_renamesTrip_derivesDurations_andMarksCommunityEventsAsHosted() throws Exception {
        String name = "migration_event_fields";
        try (Connection admin = DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
             Statement statement = admin.createStatement()) {
            statement.executeUpdate("DROP DATABASE IF EXISTS " + name);
            statement.executeUpdate("CREATE DATABASE " + name);
        }
        String url = POSTGRES.getJdbcUrl().replaceFirst("/[^/?]+(\\?|$)", "/" + name + "$1");
        Flyway.configure().dataSource(url, POSTGRES.getUsername(), POSTGRES.getPassword()).target("45").load().migrate();

        try (Connection connection = DriverManager.getConnection(url, POSTGRES.getUsername(), POSTGRES.getPassword());
             Statement statement = connection.createStatement()) {
            // Production's user_profiles was created by Hibernate: its check has another name (BUG-049)
            statement.executeUpdate("ALTER TABLE user_profiles RENAME CONSTRAINT ck_user_profiles_running_level TO user_profiles_running_level_check");
            statement.executeUpdate("""
                    INSERT INTO users (id, username, email, role, is_verified, created_at) VALUES
                        (1, 'ana', 'a@test.local', 'USER', true, now()),
                        (2, 'bea', 'b@test.local', 'USER', true, now()),
                        (3, 'cris', 'c@test.local', 'USER', true, now()),
                        (4, 'dora', 'd@test.local', 'USER', true, now()),
                        (5, 'eva', 'e@test.local', 'USER', true, now())
                    """);
            statement.executeUpdate("""
                    INSERT INTO user_profiles (user_id, running_level, followers_count, following_count, is_public_profile) VALUES
                        (1, 'BEGINNER', 0, 0, true), (2, 'INTERMEDIATE', 0, 0, true), (3, 'ADVANCED', 0, 0, true),
                        (4, 'EXPERT', 0, 0, true), (5, NULL, 0, 0, true)
                    """);
            statement.executeUpdate("""
                    INSERT INTO communities (id, public_id, name, slug, member_count, created_by_id, created_at)
                    VALUES (1, '20000000-0000-7000-8000-000000000001', 'Asaltamontes Vigo', 'asaltamontes-vigo', 1, 1, now())
                    """);
            statement.executeUpdate("""
                    INSERT INTO events (id, public_id, title, type, status, starts_at, ends_at, timezone, level, visibility, community_id, organizer_id, created_at) VALUES
                        (1, '30000000-0000-7000-8000-000000000001', 'Excursión', 'TRIP', 'SCHEDULED', now() + interval '1 day', now() + interval '1 day 90 minutes', 'Europe/Madrid', 'EXPERT', 'PUBLIC', NULL, 1, now()),
                        (2, '30000000-0000-7000-8000-000000000002', 'Entreno', 'TRAINING', 'SCHEDULED', now() + interval '2 days', NULL, 'Europe/Madrid', 'BEGINNER', 'COMMUNITY', 1, 1, now()),
                        (3, '30000000-0000-7000-8000-000000000003', 'Ruta de tres días', 'TRIP', 'SCHEDULED', now() + interval '3 days', now() + interval '6 days', 'Europe/Madrid', NULL, 'PUBLIC', NULL, 2, now()),
                        (4, '30000000-0000-7000-8000-000000000004', 'Rodaje', 'MEETUP', 'SCHEDULED', now() + interval '4 days', NULL, 'Europe/Madrid', 'INTERMEDIATE', 'PUBLIC', NULL, 2, now())
                    """);

            Flyway.configure().dataSource(url, POSTGRES.getUsername(), POSTGRES.getPassword()).load().migrate();

            // Runner levels on the new scale; TRAIL has no old equivalent, empty stays empty
            assertThat(single(statement, "SELECT string_agg(coalesce(running_level, '-'), ',' ORDER BY user_id) FROM user_profiles"))
                    .isEqualTo("STARTING,FIVE_TEN_K,HALF_PLUS,HALF_PLUS,-");
            // Event levels: EXPERT folds into ADVANCED, the rest stay
            assertThat(single(statement, "SELECT string_agg(coalesce(level, '-'), ',' ORDER BY id) FROM events"))
                    .isEqualTo("ADVANCED,BEGINNER,-,INTERMEDIATE");
            assertThat(single(statement, "SELECT string_agg(type, ',' ORDER BY id) FROM events")).isEqualTo("EVENT,TRAINING,EVENT,MEETUP");
            // An end becomes the duration (three days fit in a week); without an end there is none
            assertThat(single(statement, "SELECT string_agg(coalesce(duration_min::text, '-'), ',' ORDER BY id) FROM events"))
                    .isEqualTo("90,-,4320,-");
            // Community events were created by its staff: they stay signed by the community
            assertThat(single(statement, "SELECT string_agg(hosted_by_community::text, ',' ORDER BY id) FROM events"))
                    .isEqualTo("false,true,false,false");
            assertThat(single(statement, "SELECT count(*) FROM events WHERE no_one_left_behind")).isEqualTo("0");

            // The new checks hold
            assertThatThrownBy(() -> statement.executeUpdate("UPDATE events SET type = 'TRIP' WHERE id = 4")).isInstanceOf(SQLException.class);
            assertThatThrownBy(() -> statement.executeUpdate("UPDATE events SET level = 'EXPERT' WHERE id = 4")).isInstanceOf(SQLException.class);
            assertThatThrownBy(() -> statement.executeUpdate("UPDATE user_profiles SET running_level = 'BEGINNER' WHERE user_id = 5")).isInstanceOf(SQLException.class);
            assertThatThrownBy(() -> statement.executeUpdate("UPDATE events SET pace_min_s_per_km = 420, pace_max_s_per_km = 390 WHERE id = 4")).isInstanceOf(SQLException.class);
            assertThatThrownBy(() -> statement.executeUpdate("UPDATE events SET hosted_by_community = true WHERE id = 4")).isInstanceOf(SQLException.class);
            assertThatThrownBy(() -> statement.executeUpdate("UPDATE events SET terrain = 'LAVA' WHERE id = 4")).isInstanceOf(SQLException.class);
            assertThat(single(statement, "SELECT count(*) FROM pg_constraint WHERE conrelid = 'user_profiles'::regclass AND pg_get_constraintdef(oid) ILIKE '%running_level%'"))
                    .isEqualTo("1");
        }
    }

    private static String single(Statement statement, String sql) throws Exception {
        try (ResultSet rs = statement.executeQuery(sql)) {
            rs.next();
            return rs.getString(1);
        }
    }
}
