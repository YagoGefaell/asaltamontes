-- T66 (D-052.16): a community merged into another one from the panel. Its members, events, posts and requests move to
-- the one that is kept; the row stays (empty) so its slug redirects there, and it no longer shows in lists or searches.
-- New column, constraints and index only; nothing that existed before Flyway is altered (BUG-049).

ALTER TABLE communities ADD COLUMN merged_into_id bigint;

-- An absorbed community is an empty shell of the kept one: if the kept one is deleted, the shell goes with it
ALTER TABLE communities ADD CONSTRAINT fk_communities_merged_into
    FOREIGN KEY (merged_into_id) REFERENCES communities (id) ON DELETE CASCADE;

ALTER TABLE communities ADD CONSTRAINT ck_communities_merged_not_self
    CHECK (merged_into_id IS NULL OR merged_into_id <> id);

-- Few rows have it; the redirect looks them up by slug, and a later merge repoints the ones that pointed at the absorbed
CREATE INDEX idx_communities_merged_into ON communities (merged_into_id) WHERE merged_into_id IS NOT NULL;
