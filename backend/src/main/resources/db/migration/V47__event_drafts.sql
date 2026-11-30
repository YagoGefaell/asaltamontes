-- T57b (brief Q-4, D-052.8): drafts. An event is published only with a real meeting point (coordinates and a name that
-- is not «Por definir»), a distance, a level and a terrain; until then it is a draft only its organizer sees.
ALTER TABLE events DROP CONSTRAINT ck_events_status;
ALTER TABLE events ADD CONSTRAINT ck_events_status CHECK (status IN ('DRAFT', 'SCHEDULED', 'CANCELLED'));

-- Same UUID v7 helper as V16, for the notifications written here
CREATE OR REPLACE FUNCTION pg_temp.uuid_v7_at(ts timestamptz) RETURNS uuid
LANGUAGE sql VOLATILE AS $$
    SELECT encode(
        set_bit(set_bit(
            overlay(uuid_send(gen_random_uuid())
                    PLACING substring(int8send(floor(extract(epoch FROM ts) * 1000)::bigint) FROM 3) FROM 1 FOR 6),
            52, 1), 53, 1),
        'hex')::uuid
$$;

-- D-052.8: the future published events without a real meeting point go back to draft and their organizer is told.
-- Past and started ones are not touched. Attendees keep their rows; when it is published again they are told.
WITH moved AS (
    UPDATE events SET status = 'DRAFT'
    WHERE status = 'SCHEDULED' AND starts_at > now()
      AND (latitude IS NULL OR longitude IS NULL OR meeting_point_name IS NULL OR btrim(meeting_point_name) = ''
           OR translate(lower(btrim(meeting_point_name)), 'áéíóú', 'aeiou') = 'por definir')
    RETURNING public_id, organizer_id, title, starts_at, timezone
)
INSERT INTO notifications (public_id, recipient_id, type, target_type, target_ref, payload)
SELECT pg_temp.uuid_v7_at(now()), organizer_id, 'EVENT_MOVED_TO_DRAFT', 'EVENT', public_id::text,
       jsonb_build_object('title', title,
                          'startsAt', to_char(starts_at AT TIME ZONE 'UTC', 'YYYY-MM-DD"T"HH24:MI:SS"Z"'),
                          'timeZone', timezone)
FROM moved;

-- The future ones that stay published predate the level: «todos los niveles» until their organizer says otherwise.
-- Terrain and distance are not invented: they are required only when a published event is edited to clear them.
UPDATE events SET level = 'ALL' WHERE status = 'SCHEDULED' AND starts_at > now() AND level IS NULL;
