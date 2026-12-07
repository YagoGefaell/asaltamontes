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

/** V55 (T66) over a database with data: no community is merged, one cannot merge into itself, and the shell follows the kept one. */
class CommunityMergeMigrationIT extends AbstractIntegrationTest {

    @Test
    void v55_leavesEveryCommunityUnmerged_refusesASelfMerge_andDeletesTheShellWithTheKeptOne() throws Exception {
        String name = "migration_community_merge";
        try (Connection admin = DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
             Statement statement = admin.createStatement()) {
            statement.executeUpdate("DROP DATABASE IF EXISTS " + name);
            statement.executeUpdate("CREATE DATABASE " + name);
        }
        String url = POSTGRES.getJdbcUrl().replaceFirst("/[^/?]+(\\?|$)", "/" + name + "$1");
        Flyway.configure().dataSource(url, POSTGRES.getUsername(), POSTGRES.getPassword()).target("54").load().migrate();

        try (Connection connection = DriverManager.getConnection(url, POSTGRES.getUsername(), POSTGRES.getPassword());
             Statement statement = connection.createStatement()) {
            statement.executeUpdate("""
                    INSERT INTO users (id, username, email, role, is_verified, created_at) VALUES
                        (1, 'ana', 'a@test.local', 'USER', true, now())
                    """);
            statement.executeUpdate("""
                    INSERT INTO communities (id, public_id, slug, name, member_count, created_by_id, created_at) VALUES
                        (1, '10000000-0000-7000-8000-000000000001', 'c1', 'C1', 1, 1, now()),
                        (2, '10000000-0000-7000-8000-000000000002', 'c2', 'C2', 0, 1, now())
                    """);

            Flyway.configure().dataSource(url, POSTGRES.getUsername(), POSTGRES.getPassword()).target("55").load().migrate();

            assertThat(single(statement, "SELECT count(*) FROM communities WHERE merged_into_id IS NOT NULL")).isEqualTo("0");
            assertThatThrownBy(() -> statement.executeUpdate("UPDATE communities SET merged_into_id = 1 WHERE id = 1"))
                    .isInstanceOf(SQLException.class).hasMessageContaining("ck_communities_merged_not_self");

            statement.executeUpdate("UPDATE communities SET merged_into_id = 1 WHERE id = 2");
            statement.executeUpdate("DELETE FROM communities WHERE id = 1");
            assertThat(single(statement, "SELECT count(*) FROM communities")).isEqualTo("0");
        }
    }

    private static String single(Statement statement, String sql) throws Exception {
        try (ResultSet rs = statement.executeQuery(sql)) {
            assertThat(rs.next()).isTrue();
            return rs.getString(1);
        }
    }
}
