-- T55e (D-050): likes on posts and on comments notify their author, grouped while unread like T40c
-- ("A ana y 4 más les gusta tu publicación"). The notifications table was created by Flyway (V12), so its constraint
-- and index keep the names given there and in V19/V34 (BUG-049 does not apply).

-- A comment can now be the target of a notification (COMMENT_LIKED points to the comment it groups on)
ALTER TABLE notifications DROP CONSTRAINT ck_notifications_target_type;
ALTER TABLE notifications ADD CONSTRAINT ck_notifications_target_type
    CHECK (target_type IS NULL OR target_type IN ('EVENT', 'COMMUNITY', 'CONVERSATION', 'USER', 'POST', 'COMMENT'));

-- The grouped types gain POST_LIKED and COMMENT_LIKED. No existing row has those types, so nothing to fold.
DROP INDEX uk_notifications_group_unread;
CREATE UNIQUE INDEX uk_notifications_group_unread ON notifications (recipient_id, type, target_ref)
    WHERE read_at IS NULL
      AND type IN ('EVENT_JOINED', 'POST_COMMENT', 'COMMUNITY_JOIN_REQUEST', 'NEW_FOLLOWER', 'POST_LIKED', 'COMMENT_LIKED');
