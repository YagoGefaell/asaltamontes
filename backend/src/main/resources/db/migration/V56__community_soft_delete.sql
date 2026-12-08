-- BUG-152: a deleted community stays as a hidden row (like a merged one, V55). Its events keep pointing at it, so a
-- members-only one is still seen only by the people who were in it, and the bans of the community still apply.
ALTER TABLE communities ADD COLUMN deleted_at timestamp(6);
