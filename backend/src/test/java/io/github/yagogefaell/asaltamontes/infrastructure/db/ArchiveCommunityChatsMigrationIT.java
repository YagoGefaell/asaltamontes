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

/** V54 (T65c, D-052.6) over a database with data: every community chat is archived, with its history intact. */
class ArchiveCommunityChatsMigrationIT extends AbstractIntegrationTest {

    @Test
    void v54_archivesTheCommunityChats_keepsTheirMessages_andClearsWhatWasUnreadThere_only() throws Exception {
        String name = "migration_archive_community_chats";
        try (Connection admin = DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
             Statement statement = admin.createStatement()) {
            statement.executeUpdate("DROP DATABASE IF EXISTS " + name);
            statement.executeUpdate("CREATE DATABASE " + name);
        }
        String url = POSTGRES.getJdbcUrl().replaceFirst("/[^/?]+(\\?|$)", "/" + name + "$1");
        Flyway.configure().dataSource(url, POSTGRES.getUsername(), POSTGRES.getPassword()).target("53").load().migrate();

        try (Connection connection = DriverManager.getConnection(url, POSTGRES.getUsername(), POSTGRES.getPassword());
             Statement statement = connection.createStatement()) {
            statement.executeUpdate("""
                    INSERT INTO users (id, username, email, role, is_verified, created_at) VALUES
                        (1, 'ana', 'a@test.local', 'USER', true, now()),
                        (2, 'bea', 'b@test.local', 'USER', true, now())
                    """);
            statement.executeUpdate("""
                    INSERT INTO communities (id, public_id, slug, name, member_count, created_by_id, created_at) VALUES
                        (1, '10000000-0000-7000-8000-000000000001', 'c1', 'C1', 2, 1, now()),
                        (2, '10000000-0000-7000-8000-000000000002', 'c2', 'C2', 1, 2, now())
                    """);
            statement.executeUpdate("""
                    INSERT INTO conversations (id, public_id, chat_type, group_name, managed_by, managed_ref_id, last_message, last_message_at, created_at) VALUES
                        (1, '20000000-0000-7000-8000-000000000001', 'GROUP', 'C1', 'COMMUNITY', 1, 'dos', now(), now()),
                        (2, '20000000-0000-7000-8000-000000000002', 'GROUP', 'C2', 'COMMUNITY', 2, NULL, NULL, now()),
                        (3, '20000000-0000-7000-8000-000000000003', 'GROUP', 'Grupo', 'NONE', NULL, 'hola', now(), now())
                    """);
            statement.executeUpdate("""
                    INSERT INTO conversation_participants (conversation_id, user_id, unread_count, joined_at) VALUES
                        (1, 1, 0, now()), (1, 2, 2, now()), (2, 2, 0, now()), (3, 1, 1, now()), (3, 2, 0, now())
                    """);
            statement.executeUpdate("""
                    INSERT INTO messages (public_id, conversation_id, sender_id, content, sent_at) VALUES
                        ('30000000-0000-7000-8000-000000000001', 1, 1, 'uno', now()),
                        ('30000000-0000-7000-8000-000000000002', 1, 1, 'dos', now()),
                        ('30000000-0000-7000-8000-000000000003', 3, 2, 'hola', now())
                    """);

            Flyway.configure().dataSource(url, POSTGRES.getUsername(), POSTGRES.getPassword()).target("54").load().migrate();

            assertThat(single(statement, "SELECT string_agg((archived_at IS NOT NULL)::text, ',' ORDER BY id) FROM conversations"))
                    .isEqualTo("true,true,false");
            // Nothing is deleted: messages, participants and the preview stay
            assertThat(single(statement, "SELECT count(*) FROM messages WHERE conversation_id = 1")).isEqualTo("2");
            assertThat(single(statement, "SELECT count(*) FROM conversation_participants WHERE conversation_id = 1")).isEqualTo("2");
            assertThat(single(statement, "SELECT last_message FROM conversations WHERE id = 1")).isEqualTo("dos");
            // What was unread in a community chat stops counting; other chats keep theirs
            assertThat(single(statement, "SELECT string_agg(unread_count::text, ',' ORDER BY conversation_id, user_id) FROM conversation_participants"))
                    .isEqualTo("0,0,0,1,0");
            // A live community chat is no longer possible; other chats need no archive
            assertThatThrownBy(() -> statement.executeUpdate("""
                    INSERT INTO conversations (id, public_id, chat_type, managed_by, managed_ref_id, created_at)
                    VALUES (9, '20000000-0000-7000-8000-000000000009', 'GROUP', 'COMMUNITY', 9, now())
                    """)).isInstanceOf(SQLException.class).hasMessageContaining("ck_conversations_community_archived");
            statement.executeUpdate("""
                    INSERT INTO conversations (id, public_id, chat_type, group_name, created_at)
                    VALUES (10, '20000000-0000-7000-8000-000000000010', 'GROUP', 'Otro', now())
                    """);
        }
    }

    private static String single(Statement statement, String sql) throws Exception {
        try (ResultSet rs = statement.executeQuery(sql)) {
            assertThat(rs.next()).isTrue();
            return rs.getString(1);
        }
    }
}
