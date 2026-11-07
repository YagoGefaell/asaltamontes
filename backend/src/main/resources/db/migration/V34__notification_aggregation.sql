-- T40c1: repeated actions on the same thing become one notification while it is unread (EVENT_JOINED, POST_COMMENT,
-- COMMUNITY_JOIN_REQUEST, NEW_FOLLOWER). The notifications table was created by Flyway (V12), so its indexes keep the
-- names given there (BUG-049 does not apply).

-- How many people did it; actor_id stays the latest one and payload.recentActorIds (internal ids, never exposed)
-- keeps the latest 3, newest first.
ALTER TABLE notifications ADD COLUMN actor_count int NOT NULL DEFAULT 1;

-- NEW_FOLLOWER had no common target (it pointed to each follower): the group points to the recipient's own
-- followers, so an unread one targets her own username.
UPDATE notifications n SET target_ref = u.username
FROM users u
WHERE u.id = n.recipient_id AND n.type = 'NEW_FOLLOWER' AND n.read_at IS NULL;

-- Fold the unread ones that already exist: the newest survives with the total and the latest actors.
WITH ranked AS (
    SELECT id,
           row_number() OVER w AS rn,
           count(*) OVER (PARTITION BY recipient_id, type, target_ref) AS total,
           array_agg(actor_id) OVER (w ROWS BETWEEN UNBOUNDED PRECEDING AND UNBOUNDED FOLLOWING) AS actors
    FROM notifications
    WHERE read_at IS NULL AND actor_id IS NOT NULL AND target_ref IS NOT NULL
      AND type IN ('EVENT_JOINED', 'POST_COMMENT', 'COMMUNITY_JOIN_REQUEST', 'NEW_FOLLOWER')
    WINDOW w AS (PARTITION BY recipient_id, type, target_ref ORDER BY created_at DESC, id DESC)
), survivors AS (
    SELECT id, total, actors[1:3] AS recent FROM ranked WHERE rn = 1
), folded AS (
    UPDATE notifications n
    SET actor_count = s.total,
        payload = n.payload || jsonb_build_object('recentActorIds', to_jsonb(s.recent))
    FROM survivors s
    WHERE n.id = s.id
    RETURNING n.id
)
DELETE FROM notifications n
USING ranked r
WHERE n.id = r.id AND r.rn > 1;

-- The per-actor dedupe of these types is now implied by the group index (an actor already in the group is ignored).
DROP INDEX IF EXISTS uk_notifications_new_follower_unread;
DROP INDEX IF EXISTS uk_notifications_event_joined_unread;
DROP INDEX IF EXISTS uk_notifications_join_request_unread;
DROP INDEX IF EXISTS uk_notifications_post_comment_unread;

CREATE UNIQUE INDEX uk_notifications_group_unread ON notifications (recipient_id, type, target_ref)
    WHERE read_at IS NULL AND type IN ('EVENT_JOINED', 'POST_COMMENT', 'COMMUNITY_JOIN_REQUEST', 'NEW_FOLLOWER');
