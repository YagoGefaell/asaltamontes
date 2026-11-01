-- T24c: account deletion with a grace period (D-025). Only new columns on a table that already exists; no constraint or
-- index that existed before Flyway is touched (BUG-049).
-- deletion_requested_at: she asked to delete her account; from then on she is hidden and has no sessions. Logging in
--   again before the grace period ends clears it (recovery). Existing rows have none.
-- deleted_at: the purge ran. The row stays as an anonymous tombstone (no username, email, password or profile data) so
--   that the messages, events and communities of other people that pointed at her keep their foreign keys.
ALTER TABLE users ADD COLUMN deletion_requested_at timestamp(6);
ALTER TABLE users ADD COLUMN deleted_at timestamp(6);

-- What the purge job scans: only the accounts waiting for it (a handful), not the whole table
CREATE INDEX idx_users_pending_deletion ON users (deletion_requested_at)
    WHERE deletion_requested_at IS NOT NULL AND deleted_at IS NULL;
