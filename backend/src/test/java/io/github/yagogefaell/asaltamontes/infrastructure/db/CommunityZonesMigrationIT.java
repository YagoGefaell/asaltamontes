package io.github.yagogefaell.asaltamontes.infrastructure.db;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.HashMap;
import java.util.Map;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;

import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;

/** V60 (T82, D-064.2, D-081) over a database with communities: which ones go to Vigo, which to Madeira and which stay out. */
class CommunityZonesMigrationIT extends AbstractIntegrationTest {

    @Test
    void v60_placesTheExistingCommunitiesByNameOrCity_asWholeWords() throws Exception {
        String name = "migration_community_zones";
        try (Connection admin = DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
             Statement statement = admin.createStatement()) {
            statement.executeUpdate("DROP DATABASE IF EXISTS " + name);
            statement.executeUpdate("CREATE DATABASE " + name);
        }
        String url = POSTGRES.getJdbcUrl().replaceFirst("/[^/?]+(\\?|$)", "/" + name + "$1");
        Flyway.configure().dataSource(url, POSTGRES.getUsername(), POSTGRES.getPassword()).target("59").load().migrate();

        try (Connection connection = DriverManager.getConnection(url, POSTGRES.getUsername(), POSTGRES.getPassword());
             Statement statement = connection.createStatement()) {
            statement.executeUpdate("""
                    INSERT INTO users (id, username, email, role, is_verified, created_at) VALUES
                        (1, 'ana', 'a@test.local', 'USER', true, now())
                    """);
            String[][] rows = {
                // slug, name, city
                {"trail-vigo", "Trail Vigo", null},
                {"corredoras", "Corredoras", "O Porriño"},
                {"porrino", "Porrino corre", null},
                {"mos-corre", "MOS corre", null},
                {"nigran", "Nigran Trail", null},
                {"moana", "Moaña en marcha", null},
                {"bayona", "Bayona Runners", null},
                {"cangas-morrazo", "Cangas do Morrazo Trail", null},
                {"hermosa", "Hermosa Trail", null},
                {"vigor", "Vigor Runners", null},
                {"narcea", "Montañeras de Cangas del Narcea", null},
                {"onis", "Trail", "Cangas de Onís"},
                {"funchal", "Club", "Funchal"},
                {"madeira", "Trail Madeira", null},
                {"madrid", "Madrid Trail", "Madrid"},
                {"sin-ciudad", "Asaltamontes", null},
            };
            int id = 1;
            for (String[] row : rows) {
                statement.executeUpdate(String.format("""
                        INSERT INTO communities (id, public_id, slug, name, city, member_count, created_by_id, created_at)
                        VALUES (%d, '10000000-0000-7000-8000-%012d', '%s', '%s', %s, 1, 1, now())
                        """, id, id, row[0], row[1], row[2] == null ? "NULL" : "'" + row[2] + "'"));
                id++;
            }
            statement.executeUpdate(String.format("""
                    INSERT INTO communities (id, public_id, slug, name, member_count, created_by_id, created_at, deleted_at)
                    VALUES (%d, '10000000-0000-7000-8000-%012d', 'borrada', 'Vigo borrada', 0, 1, now(), now())
                    """, id, id));

            Flyway.configure().dataSource(url, POSTGRES.getUsername(), POSTGRES.getPassword()).target("60").load().migrate();

            Map<String, String> zoneOf = new HashMap<>();
            try (ResultSet rs = statement.executeQuery(
                    "SELECT c.slug, z.slug FROM communities c LEFT JOIN zones z ON z.id = c.zone_id")) {
                while (rs.next()) {
                    zoneOf.put(rs.getString(1), rs.getString(2));
                }
            }
            assertThat(zoneOf).containsEntry("trail-vigo", "vigo").containsEntry("corredoras", "vigo")
                    .containsEntry("porrino", "vigo").containsEntry("mos-corre", "vigo").containsEntry("nigran", "vigo")
                    .containsEntry("moana", "vigo").containsEntry("bayona", "vigo").containsEntry("cangas-morrazo", "vigo")
                    .containsEntry("funchal", "madeira").containsEntry("madeira", "madeira")
                    .containsEntry("hermosa", null).containsEntry("vigor", null).containsEntry("narcea", null)
                    .containsEntry("onis", null).containsEntry("madrid", null).containsEntry("sin-ciudad", null)
                    .containsEntry("borrada", null);

            try (ResultSet rs = statement.executeQuery(
                    "SELECT string_agg(slug || ':' || country || ':' || active, ',' ORDER BY slug) FROM zones")) {
                assertThat(rs.next()).isTrue();
                assertThat(rs.getString(1)).isEqualTo("madeira:PT:true,vigo:ES:true");
            }
            try (ResultSet rs = statement.executeQuery("SELECT count(*) FROM zones WHERE public_id IS NULL")) {
                assertThat(rs.next()).isTrue();
                assertThat(rs.getInt(1)).isZero();
            }
            // D-081: no community has a place yet (their captains pick it), and there is no table of zone requests
            try (ResultSet rs = statement.executeQuery(
                    "SELECT count(*) FILTER (WHERE latitude IS NOT NULL OR country IS NOT NULL), to_regclass('zone_requests') IS NULL FROM communities")) {
                assertThat(rs.next()).isTrue();
                assertThat(rs.getInt(1)).isZero();
                assertThat(rs.getBoolean(2)).isTrue();
            }
        }
    }
}
