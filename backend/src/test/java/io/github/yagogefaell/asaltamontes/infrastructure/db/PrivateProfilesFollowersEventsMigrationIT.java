package io.github.yagogefaell.asaltamontes.infrastructure.db;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;

import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;

/** V70 (T129): private profiles open to everyone narrow to their followers; the rest and the events stay as they were. */
class PrivateProfilesFollowersEventsMigrationIT extends AbstractIntegrationTest {

    @Test
    void v70_narrowsOnlyThePrivateProfilesOpenToEveryone() throws Exception {
        String name = "migration_private_followers";
        try (Connection admin = DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
             Statement statement = admin.createStatement()) {
            statement.executeUpdate("DROP DATABASE IF EXISTS " + name);
            statement.executeUpdate("CREATE DATABASE " + name);
        }
        String url = POSTGRES.getJdbcUrl().replaceFirst("/[^/?]+(\\?|$)", "/" + name + "$1");
        Flyway.configure().dataSource(url, POSTGRES.getUsername(), POSTGRES.getPassword()).target("69").load().migrate();

        try (Connection connection = DriverManager.getConnection(url, POSTGRES.getUsername(), POSTGRES.getPassword());
             Statement statement = connection.createStatement()) {
            statement.executeUpdate("""
                    INSERT INTO users (id, username, email, role, is_verified, created_at) VALUES
                        (1, 'priv_open', 'a@test.local', 'USER', true, now()),
                        (2, 'priv_friends', 'b@test.local', 'USER', true, now()),
                        (3, 'pub_open', 'c@test.local', 'USER', true, now())
                    """);
            statement.executeUpdate("""
                    INSERT INTO user_profiles (user_id, followers_count, following_count, is_public_profile, event_visibility) VALUES
                        (1, 0, 0, false, 'PUBLIC'),
                        (2, 0, 0, false, 'FRIENDS'),
                        (3, 0, 0, true, 'PUBLIC')
                    """);

            Flyway.configure().dataSource(url, POSTGRES.getUsername(), POSTGRES.getPassword()).target("70").load().migrate();

            assertThat(visibility(statement, 1)).isEqualTo("FOLLOWERS");
            assertThat(visibility(statement, 2)).isEqualTo("FRIENDS");
            assertThat(visibility(statement, 3)).isEqualTo("PUBLIC");
        }
    }

    private static String visibility(Statement statement, long userId) throws Exception {
        try (ResultSet rs = statement.executeQuery("SELECT event_visibility FROM user_profiles WHERE user_id = " + userId)) {
            assertThat(rs.next()).isTrue();
            return rs.getString(1);
        }
    }
}
