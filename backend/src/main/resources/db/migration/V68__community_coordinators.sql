-- T76 (D-061, D-077): a coordinator is a captain (OWNER or MODERATOR) of a verified community designated by the
-- administration from the panel. The mark lives on her membership row and only a captain can carry it: demoting or
-- expelling her clears it. Existing rows: nobody is designated yet (the panel shows which verified communities lack it).
-- Only a new column and its constraint: nothing that existed before Flyway is altered (BUG-049).

ALTER TABLE community_members ADD COLUMN designated_at timestamp(6);
ALTER TABLE community_members ADD CONSTRAINT ck_community_members_designated_captain
    CHECK (designated_at IS NULL OR role IN ('OWNER', 'MODERATOR'));
