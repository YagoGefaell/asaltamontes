-- T79a (D-063): «¿Fuiste?». attended NULL = without confirming, which is not «no». The organizer's mark (or the
-- captains' one on a signed event) wins over hers. celebrated_at: when the event was over and the question was sent;
-- both can answer for 7 days from it.
ALTER TABLE event_attendees ADD COLUMN attended boolean;
ALTER TABLE event_attendees ADD COLUMN attended_source varchar(20);
ALTER TABLE event_attendees ADD COLUMN attended_at timestamptz;
ALTER TABLE event_attendees ADD CONSTRAINT ck_event_attendees_attended_source
    CHECK (attended_source IN ('SELF', 'ORGANIZER'));
-- The three go together: all set or all empty
ALTER TABLE event_attendees ADD CONSTRAINT ck_event_attendees_attended
    CHECK ((attended IS NULL) = (attended_source IS NULL) AND (attended IS NULL) = (attended_at IS NULL));

ALTER TABLE events ADD COLUMN celebrated_at timestamptz;
