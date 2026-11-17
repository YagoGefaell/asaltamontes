-- T46a (D-041): service statistics for the administration panel. Only COUNTs over indexes (the panel must not load the
-- database), so the column and the indexes those counts need are created here. Nothing that existed before Flyway is
-- touched (BUG-049): one new column and new indexes.

-- Last day the user connected to the app (STOMP connection); written at most once a day by UserActivityRecorder.
-- A date, not a timestamp: the minimum personal data that answers "how many users came this week".
ALTER TABLE users ADD COLUMN last_active_on date;

-- The people (not the hidden STAFF account, not purged, not waiting for deletion): the base of every user figure.
-- Partial indexes with that predicate, so the counts are index-only scans over a small structure.
CREATE INDEX idx_users_people_created ON users (created_at)
    WHERE account_type = 'PERSON' AND deleted_at IS NULL AND deletion_requested_at IS NULL;
CREATE INDEX idx_users_people_last_active ON users (last_active_on)
    WHERE last_active_on IS NOT NULL AND account_type = 'PERSON' AND deleted_at IS NULL AND deletion_requested_at IS NULL;
-- Suspended accounts are a handful: the index holds only those that have ever been suspended
CREATE INDEX idx_users_suspended ON users (id) WHERE suspended_permanently OR suspended_until IS NOT NULL;

-- Messages sent today / in 7 days (the existing indexes start with the conversation); partial so that the count is an
-- index-only scan and the index does not grow with system messages
CREATE INDEX idx_messages_user_sent_at ON messages (sent_at) WHERE type = 'USER';
-- Events and communities created recently
CREATE INDEX idx_events_created_at ON events (created_at);
CREATE INDEX idx_communities_created_at ON communities (created_at);
