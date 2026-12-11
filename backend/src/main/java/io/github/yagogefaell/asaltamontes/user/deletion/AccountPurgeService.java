package io.github.yagogefaell.asaltamontes.user.deletion;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.yagogefaell.asaltamontes.admin.domain.AdminAction;
import io.github.yagogefaell.asaltamontes.admin.domain.AdminAuditLog;
import io.github.yagogefaell.asaltamontes.admin.repository.AdminAuditLogRepository;
import io.github.yagogefaell.asaltamontes.auth.service.AccountDeletionProperties;
import io.github.yagogefaell.asaltamontes.community.service.CommunityService;
import io.github.yagogefaell.asaltamontes.event.service.EventService;
import io.github.yagogefaell.asaltamontes.media.service.MediaCleanupService;
import io.github.yagogefaell.asaltamontes.message.repository.ConversationParticipantRepository;
import io.github.yagogefaell.asaltamontes.message.service.GroupService;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import io.github.yagogefaell.asaltamontes.user.repository.UserAccountRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import lombok.RequiredArgsConstructor;

/**
 * The definitive deletion of an account (T24c, D-025), run by {@link AccountPurgeJob} once the grace period is over.
 * <p>
 * The {@code users} row is NOT deleted: it becomes an anonymous tombstone (random username, unusable email, no password,
 * no profile data) so that the messages, events, communities and moderation records of other people that point at her
 * keep their foreign keys and their meaning ("Usuaria eliminada"). This is what resolves BUG-065 (the FKs of messages,
 * events, communities and memberships used to make a physical delete fail) and BUG-068 (group rules).
 * <ul>
 *   <li>Deleted: sessions, tokens, follows and requests, blocks, notifications (received and caused), preferences, join
 *   requests, mutes, push devices, memberships, her feedback, her zone requests, her profile posts, comments and likes, her images (rows and files) except
 *   the photos of her community posts, her ban records.</li>
 *   <li>Applied through the services that own the rules: she leaves her groups (the last admin is replaced, an empty group
 *   disappears), her communities pass to a moderator or the oldest member (or disappear with their chat if nobody is left),
 *   the events she organizes that are not over are cancelled and the attendees told, she gives up her places in the others.</li>
 *   <li>Kept, anonymised: the messages she wrote (their sender is the tombstone) and the usernames in system messages
 *   ("ana salió del grupo") are rewritten to the tombstone name; her community posts with their photos, which are signed
 *   by the community (D-032, T38c); her product events (T69a), without her id.</li>
 *   <li>Kept on purpose: the version of the terms she accepted and its date ({@code terms_version}, {@code terms_accepted_at}): proof of consent that identifies nobody once the account is a tombstone (T25c); reports she filed or that are about her and the audit log (moderation and legal records, with
 *   their own retention) and her place in finished events.</li>
 * </ul>
 * Everything happens in one transaction: either the whole account is purged or nothing is.
 */
@Service
@RequiredArgsConstructor
public class AccountPurgeService {

    private static final Logger log = LoggerFactory.getLogger(AccountPurgeService.class);
    static final String DELETED_NAME = "Usuaria eliminada";

    private final UserAccountRepository userRepository;
    private final AccountDeletionProperties properties;
    private final EventService eventService;
    private final CommunityService communityService;
    private final GroupService groupService;
    private final ConversationParticipantRepository participantRepository;
    private final MediaCleanupService mediaCleanup;
    private final AdminAuditLogRepository auditLog;
    private final JdbcTemplate jdbc;
    @PersistenceContext
    private EntityManager entityManager;

    /**
     * Purges one account if it is still due (asked to be deleted, grace period over, not purged yet). The row is locked
     * first, so a login that recovers the account at the same moment and this run are serialised: one of them wins.
     * Returns whether it was purged.
     */
    @Transactional
    public boolean purge(Long userId) {
        LocalDateTime cutoff = LocalDateTime.now().minus(properties.getGracePeriod());
        boolean due = !jdbc.queryForList("""
                SELECT id FROM users
                WHERE id = ? AND deleted_at IS NULL AND deletion_requested_at IS NOT NULL AND deletion_requested_at <= ?
                FOR UPDATE SKIP LOCKED
                """, Long.class, userId, java.sql.Timestamp.valueOf(cutoff)).isEmpty();
        if (!due) {
            return false;
        }
        UserAccount user = userRepository.findById(userId).orElseThrow();
        String oldUsername = user.getUsername();
        String ghost = "deleted-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        // Chats where her old username may be written in system messages; read before she leaves them
        Long[] conversationIds = jdbc.queryForList("SELECT conversation_id FROM conversation_participants WHERE user_id = ?",
                Long.class, userId).toArray(Long[]::new);

        // What other people share with her goes through the services that own the rules
        eventService.closeEventsOfDeletedAccount(userId);
        communityService.withdrawAccount(userId);
        for (UUID group : participantRepository.findManualGroupPublicIdsOf(userId)) {
            groupService.leave(group, user);
        }
        entityManager.flush();
        entityManager.clear();

        deleteTheirTraces(userId);
        // Rows and files; the references that survive (a cover, a group image) are cleared first
        mediaCleanup.deleteAllOwnedBy(userId);
        entityManager.clear();
        anonymise(userId, ghost);
        rewriteUsernameInSystemMessages(userId, oldUsername, ghost, conversationIds);

        AdminAuditLog entry = new AdminAuditLog();
        entry.setAction(AdminAction.ACCOUNT_PURGED);
        entry.setTargetUserId(userId);
        auditLog.save(entry);
        // The id is internal and the account is already anonymous: nothing personal in the log
        log.info("Account {} purged", userId);
        return true;
    }

    private void deleteTheirTraces(Long id) {
        // Counters of the people around her first, while the follow rows still exist
        jdbc.update("UPDATE user_profiles SET followers_count = GREATEST(followers_count - 1, 0) WHERE user_id IN (SELECT following_id FROM user_follow WHERE follower_id = ?)", id);
        jdbc.update("UPDATE user_profiles SET following_count = GREATEST(following_count - 1, 0) WHERE user_id IN (SELECT follower_id FROM user_follow WHERE following_id = ?)", id);
        jdbc.update("DELETE FROM user_follow WHERE follower_id = ? OR following_id = ?", id, id);
        jdbc.update("DELETE FROM follow_requests WHERE follower_id = ? OR followed_id = ?", id, id);
        jdbc.update("DELETE FROM user_blocks WHERE blocker_id = ? OR blocked_id = ?", id, id);
        // BUG-111: she leaves the groups of other people (one notification for several actors) instead of taking them down
        // with her; a group with nobody else left in it goes with the delete below
        jdbc.update("""
                UPDATE notifications n
                SET actor_count = n.actor_count - 1,
                    payload = jsonb_set(CASE WHEN n.actor_id = ? THEN n.payload - 'excerpt' ELSE n.payload END, '{recentActorIds}', s.remaining),
                    actor_id = CASE WHEN n.actor_id = ? THEN CAST(s.remaining->>0 AS bigint) ELSE n.actor_id END
                FROM (SELECT g.id, r.remaining
                      FROM notifications g
                      CROSS JOIN LATERAL (SELECT COALESCE(jsonb_agg(e.v ORDER BY e.i), '[]'::jsonb) AS remaining
                                          FROM jsonb_array_elements(g.payload->'recentActorIds') WITH ORDINALITY AS e(v, i)
                                          WHERE e.v <> to_jsonb(CAST(? AS bigint))) r
                      WHERE g.recipient_id <> ? AND g.actor_count > 1 AND jsonb_typeof(g.payload->'recentActorIds') = 'array'
                        AND g.payload->'recentActorIds' @> to_jsonb(CAST(? AS bigint))
                        AND jsonb_array_length(r.remaining) > 0) s
                WHERE n.id = s.id
                """, id, id, id, id, id);
        jdbc.update("DELETE FROM notifications WHERE recipient_id = ? OR actor_id = ?", id, id);
        jdbc.update("DELETE FROM notification_preferences WHERE user_id = ?", id);
        jdbc.update("DELETE FROM push_preferences WHERE user_id = ?", id);
        // T42a: the users row stays as a tombstone, so the FK cascade would not run; a token left behind keeps pushing
        jdbc.update("DELETE FROM push_devices WHERE user_id = ?", id);
        jdbc.update("DELETE FROM community_join_requests WHERE user_id = ?", id);
        jdbc.update("DELETE FROM community_mutes WHERE user_id = ?", id);
        // Her feedback is free text of hers (T25d): it goes, it is not kept anonymously
        jdbc.update("DELETE FROM feedback WHERE user_id = ?", id);
        // T82: the zones she asked for are free text of hers too
        jdbc.update("DELETE FROM zone_requests WHERE requested_by_id = ?", id);
        jdbc.update("DELETE FROM account_tokens WHERE user_id = ?", id);
        jdbc.update("DELETE FROM refresh_sessions WHERE user_id = ?", id);
        // Chats managed by a community or an event follow those; what is left of hers (finished events) goes. Private chats stay.
        jdbc.update("DELETE FROM conversation_participants WHERE user_id = ? AND conversation_id IN (SELECT id FROM conversations WHERE managed_by <> 'NONE')", id);

        // Her likes and comments on other people's posts, with the counters of those posts
        jdbc.update("UPDATE posts SET like_count = GREATEST(like_count - 1, 0) WHERE id IN (SELECT post_id FROM post_likes WHERE user_id = ?)", id);
        jdbc.update("DELETE FROM post_likes WHERE user_id = ?", id);
        jdbc.update("DELETE FROM post_comment_likes WHERE user_id = ?", id);
        jdbc.update("""
                UPDATE posts p SET comment_count = GREATEST(p.comment_count - c.n, 0)
                FROM (SELECT post_id, count(*) AS n FROM post_comments WHERE author_id = ? AND deleted_at IS NULL GROUP BY post_id) c
                WHERE p.id = c.post_id
                """, id);
        jdbc.update("DELETE FROM post_comments WHERE author_id = ?", id);
        // Her profile posts: their photos, likes and comments of others go with them (ON DELETE CASCADE). Her community
        // posts stay: they are signed by the community (D-032, T38c) and now point at the anonymous tombstone
        // Her community posts that were already deleted (by her or by moderation) go too: only the live ones are kept
        jdbc.update("DELETE FROM posts WHERE author_id = ? AND (community_id IS NULL OR deleted_at IS NOT NULL)", id);
        // T69a: her product events stay in the weekly figures, but anonymous: no longer hers, nor linked to one another
        jdbc.update("UPDATE product_events SET user_id = NULL WHERE user_id = ?", id);
    }

    private void anonymise(Long id, String ghost) {
        jdbc.update("""
                UPDATE user_profiles SET full_name = ?, bio = NULL, city = NULL, profile_picture_url = NULL, avatar_media_id = NULL,
                    running_level = NULL, birth_date = NULL, phone_number = NULL, followers_count = 0, following_count = 0,
                    is_public_profile = false, dm_policy = 'NOBODY', home_lat = NULL, home_lng = NULL,
                    updated_at = now()
                WHERE user_id = ?
                """, DELETED_NAME, id);
        jdbc.update("""
                UPDATE users SET username = ?, email = ?, password_hash = NULL, is_verified = false, role = 'USER',
                    last_connection = NULL, last_active_on = NULL, suspended_until = NULL, suspended_permanently = false, verified_at = NULL, deleted_at = now(), updated_at = now()
                WHERE id = ?
                """, ghost, ghost + "@deleted.invalid", id);
    }

    /**
     * System messages ("ana salió del grupo", "X hizo administradora a ana") and the preview of the chat list carry her
     * username as text. They are rewritten in her chats, and in the ones she acted in.
     */
    private void rewriteUsernameInSystemMessages(Long id, String oldUsername, String ghost, Long[] conversationIds) {
        String escaped = oldUsername.replaceAll("[^A-Za-z0-9_]", "\\\\$0");
        String pattern = "(?<![A-Za-z0-9._])" + escaped + "(?![A-Za-z0-9._])";
        // In the JSON payload only whole string values are replaced, so the result is always valid JSON (a username like "true" or "role")
        String jsonPattern = "(?<=\")" + escaped + "(?=\")";
        jdbc.update(con -> {
            var ps = con.prepareStatement("""
                    UPDATE messages SET content = regexp_replace(content, ?, ?, 'gi'),
                        system_payload = CASE WHEN system_payload IS NULL THEN NULL
                                              ELSE regexp_replace(system_payload::text, ?, ?, 'gi')::jsonb END
                    WHERE type = 'SYSTEM' AND (sender_id = ? OR conversation_id = ANY (?))
                    """);
            ps.setString(1, pattern);
            ps.setString(2, ghost);
            ps.setString(3, jsonPattern);
            ps.setString(4, ghost);
            ps.setLong(5, id);
            ps.setArray(6, con.createArrayOf("bigint", conversationIds));
            return ps;
        });
        jdbc.update(con -> {
            var ps = con.prepareStatement("""
                    UPDATE conversations SET last_message = regexp_replace(last_message, ?, ?, 'gi')
                    WHERE id = ANY (?) AND last_message IS NOT NULL
                    """);
            ps.setString(1, pattern);
            ps.setString(2, ghost);
            ps.setArray(3, con.createArrayOf("bigint", conversationIds));
            return ps;
        });
    }

    /** For the job: the accounts waiting, oldest first. */
    List<Long> due(int limit) {
        LocalDateTime cutoff = LocalDateTime.now().minus(properties.getGracePeriod());
        return userRepository.findDueForPurge(cutoff, org.springframework.data.domain.Limit.of(limit));
    }
}
