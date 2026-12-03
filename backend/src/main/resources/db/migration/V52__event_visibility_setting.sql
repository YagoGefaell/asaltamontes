-- T94 (D-075): who can see the events is a setting of the community (its events) or of the user (her personal ones),
-- not a choice of each event. A new event takes it; changing it moves the future events already created. Existing
-- events keep the visibility they have. Personal events gain FOLLOWERS (Yago, #417): her accepted followers.
ALTER TABLE communities ADD COLUMN event_visibility varchar(20) NOT NULL DEFAULT 'PUBLIC';
ALTER TABLE communities ADD CONSTRAINT ck_communities_event_visibility CHECK (event_visibility IN ('PUBLIC', 'COMMUNITY'));

ALTER TABLE user_profiles ADD COLUMN event_visibility varchar(20) NOT NULL DEFAULT 'PUBLIC';
ALTER TABLE user_profiles ADD CONSTRAINT ck_user_profiles_event_visibility
    CHECK (event_visibility IN ('PUBLIC', 'FOLLOWERS', 'FRIENDS'));

-- V50 created both constraints of events with these names
ALTER TABLE events DROP CONSTRAINT ck_events_visibility;
ALTER TABLE events ADD CONSTRAINT ck_events_visibility CHECK (visibility IN ('PUBLIC', 'COMMUNITY', 'FOLLOWERS', 'FRIENDS'));
ALTER TABLE events DROP CONSTRAINT ck_events_community_visibility;
ALTER TABLE events ADD CONSTRAINT ck_events_community_visibility CHECK (
    visibility = 'PUBLIC'
    OR (visibility = 'COMMUNITY' AND community_id IS NOT NULL)
    OR (visibility IN ('FOLLOWERS', 'FRIENDS') AND community_id IS NULL));
