-- T95 (D-076): a visibility chosen on purpose for one event is kept when the setting of its community or of its
-- organizer changes. Existing events whose visibility differs from their current setting were chosen by hand (before
-- T94 every event chose its own), so they are marked; the rest follow the setting.
ALTER TABLE events ADD COLUMN visibility_custom boolean NOT NULL DEFAULT false;

UPDATE events e SET visibility_custom = true
WHERE e.visibility <> COALESCE(
    (SELECT c.event_visibility FROM communities c WHERE c.id = e.community_id),
    (SELECT p.event_visibility FROM user_profiles p WHERE p.user_id = e.organizer_id AND e.community_id IS NULL),
    'PUBLIC');

-- Yago, #418: whether any member may open (make public) an event of a members-only community, or only its captains
ALTER TABLE communities ADD COLUMN members_open_events boolean NOT NULL DEFAULT false;
