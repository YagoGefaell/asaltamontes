-- T69c (D-052.13, V-6): a post the administration marks by hand as «Duplica una quedada» (an event told as a post
-- instead of being published as an event). The panel counts them per week; the goal is 0. Only the moment of the mark
-- is kept: who marked it goes to the audit log, nothing of the author. New column and index only (BUG-049).

ALTER TABLE posts ADD COLUMN duplicates_event_at timestamp(6) with time zone;

-- The weekly count of the panel reads only the marked posts, by the week they were published
CREATE INDEX idx_posts_duplicates_event ON posts (created_at) WHERE duplicates_event_at IS NOT NULL;
