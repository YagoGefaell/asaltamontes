-- T87a (D-067.1): a first event without fear. All new columns are nullable or have a default, so existing events
-- stay as they are (no host, nothing in «Qué saber»).

-- The host: chosen by the organizer among the people going (or herself). Emptied when she leaves the event.
ALTER TABLE events ADD COLUMN host_id bigint;
ALTER TABLE events ADD CONSTRAINT fk_events_host FOREIGN KEY (host_id) REFERENCES users (id) ON DELETE SET NULL;
CREATE INDEX idx_events_host ON events (host_id) WHERE host_id IS NOT NULL;

-- «Qué saber»: photo of the meeting point (an upload of the organizer, same pattern as T17c: media id + URL of the
-- medium variant), what to bring, a stop on the way (with an optional note, «café al final») and where they regroup.
ALTER TABLE events ADD COLUMN meeting_point_photo_media_id uuid;
ALTER TABLE events ADD COLUMN meeting_point_photo_url varchar(255);
ALTER TABLE events ADD COLUMN what_to_bring varchar(300);
ALTER TABLE events ADD COLUMN has_stop boolean NOT NULL DEFAULT false;
ALTER TABLE events ADD COLUMN stop_note varchar(120);
ALTER TABLE events ADD COLUMN regroup_point varchar(200);

ALTER TABLE events ADD CONSTRAINT fk_events_meeting_point_photo
    FOREIGN KEY (meeting_point_photo_media_id) REFERENCES media (id) ON DELETE SET NULL;
-- Partial index: the orphan cleanup and ON DELETE SET NULL look rows up by media id
CREATE INDEX idx_events_meeting_point_photo ON events (meeting_point_photo_media_id)
    WHERE meeting_point_photo_media_id IS NOT NULL;
