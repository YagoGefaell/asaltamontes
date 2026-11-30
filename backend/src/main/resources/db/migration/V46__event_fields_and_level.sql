-- T57a (brief of 2026-11-30, D-052): what a runner needs to decide whether to go, and the level back.

-- 1. Level of an event (D-052.2): required to publish from T57b on. Scale BEGINNER / INTERMEDIATE / ADVANCED / ALL;
--    EXPERT folds into ADVANCED. events was created by V5, so its constraint names are the ones written there.
ALTER TABLE events DROP CONSTRAINT ck_events_level;
UPDATE events SET level = 'ADVANCED' WHERE level = 'EXPERT';
ALTER TABLE events ADD CONSTRAINT ck_events_level CHECK (level IN ('BEGINNER', 'INTERMEDIATE', 'ADVANCED', 'ALL'));

-- 2. Level of a runner (optional, shown from Q2 on): STARTING / FIVE_TEN_K / HALF_PLUS / TRAIL. TRAIL has no old
--    equivalent and stays empty. user_profiles predates Flyway: its check is found by its definition (BUG-049).
DO $$
DECLARE c record;
BEGIN
    FOR c IN SELECT conname FROM pg_constraint
             WHERE conrelid = 'user_profiles'::regclass AND contype = 'c' AND pg_get_constraintdef(oid) ILIKE '%running_level%'
    LOOP
        EXECUTE format('ALTER TABLE user_profiles DROP CONSTRAINT %I', c.conname);
    END LOOP;
END $$;
UPDATE user_profiles SET running_level = CASE running_level
        WHEN 'BEGINNER' THEN 'STARTING'
        WHEN 'INTERMEDIATE' THEN 'FIVE_TEN_K'
        WHEN 'ADVANCED' THEN 'HALF_PLUS'
        WHEN 'EXPERT' THEN 'HALF_PLUS'
    END
    WHERE running_level IS NOT NULL;
ALTER TABLE user_profiles ADD CONSTRAINT ck_user_profiles_running_level
    CHECK (running_level IN ('STARTING', 'FIVE_TEN_K', 'HALF_PLUS', 'TRAIL'));

-- 3. Types of the brief (Q-7): MEETUP = open run, TRAINING = community training, RACE = race, EVENT = anything else.
ALTER TABLE events DROP CONSTRAINT ck_events_type;
UPDATE events SET type = 'EVENT' WHERE type = 'TRIP';
ALTER TABLE events ADD CONSTRAINT ck_events_type CHECK (type IN ('MEETUP', 'TRAINING', 'RACE', 'EVENT'));

-- 4. New fields. Pace in seconds per km (SI, D-019); duration replaces "ends at" in the form, ends_at is derived from it.
--    hosted_by_community: signed by the community («Quedada de Asaltamontes Vigo ✓»), only its staff may set it.
ALTER TABLE events ADD COLUMN terrain varchar(10);
ALTER TABLE events ADD COLUMN pace_min_s_per_km integer;
ALTER TABLE events ADD COLUMN pace_max_s_per_km integer;
ALTER TABLE events ADD COLUMN no_one_left_behind boolean NOT NULL DEFAULT false;
ALTER TABLE events ADD COLUMN duration_min integer;
ALTER TABLE events ADD COLUMN route_url varchar(500);
ALTER TABLE events ADD COLUMN external_url varchar(500);
ALTER TABLE events ADD COLUMN hosted_by_community boolean NOT NULL DEFAULT false;

ALTER TABLE events ADD CONSTRAINT ck_events_terrain CHECK (terrain IN ('ROAD', 'TRACK', 'TRAIL', 'MIXED'));
ALTER TABLE events ADD CONSTRAINT ck_events_pace CHECK (
    (pace_min_s_per_km IS NULL OR pace_min_s_per_km BETWEEN 120 AND 1200)
    AND (pace_max_s_per_km IS NULL OR pace_max_s_per_km BETWEEN 120 AND 1200)
    AND (pace_min_s_per_km IS NULL OR pace_max_s_per_km IS NULL OR pace_min_s_per_km <= pace_max_s_per_km));
ALTER TABLE events ADD CONSTRAINT ck_events_duration CHECK (duration_min IS NULL OR duration_min BETWEEN 1 AND 10080);
ALTER TABLE events ADD CONSTRAINT ck_events_hosted CHECK (NOT hosted_by_community OR community_id IS NOT NULL);

-- The events that already had an end keep it as their duration (whole minutes, at most a week: an event can last several days)
UPDATE events SET duration_min = LEAST(10080, GREATEST(1, CEIL(EXTRACT(EPOCH FROM (ends_at - starts_at)) / 60)))
    WHERE ends_at IS NOT NULL;

-- Until T57a only the staff of a community could create its events (EventService.create), so the existing ones are
-- the community's own: they keep showing as «Quedada de <comunidad>».
UPDATE events SET hosted_by_community = true WHERE community_id IS NOT NULL;
