-- T72 (D-059): «Solo amigas», a personal event that only her friends (mutual follow) see. FRIENDS never has a
-- community; COMMUNITY always has one; PUBLIC may have one or not. Existing rows already meet it (the old check required
-- a community for COMMUNITY). V5 created both constraints, so their names are the ones written there.
ALTER TABLE events DROP CONSTRAINT ck_events_visibility;
ALTER TABLE events ADD CONSTRAINT ck_events_visibility CHECK (visibility IN ('PUBLIC', 'COMMUNITY', 'FRIENDS'));

ALTER TABLE events DROP CONSTRAINT ck_events_community_visibility;
ALTER TABLE events ADD CONSTRAINT ck_events_community_visibility CHECK (
    visibility = 'PUBLIC'
    OR (visibility = 'COMMUNITY' AND community_id IS NOT NULL)
    OR (visibility = 'FRIENDS' AND community_id IS NULL));
