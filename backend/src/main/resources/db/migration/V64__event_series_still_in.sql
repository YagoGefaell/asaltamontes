-- T80c (D-065.4b): «¿Sigues en la serie?». After 3 occurrences in a row she was going to without confirming she went, a
-- member of a series is asked whether she stays; without an answer in 7 days she leaves the ones to come.
-- still_in_asked_at: when she was asked; null = no question pending.
-- still_in_answered_at: her last «Sí»; only the occurrences after it (and after joined_at) count again.
ALTER TABLE event_series_members ADD COLUMN still_in_asked_at timestamp(6) with time zone;
ALTER TABLE event_series_members ADD COLUMN still_in_answered_at timestamp(6) with time zone;

-- The daily job finds the questions without an answer
CREATE INDEX idx_event_series_members_still_in ON event_series_members (still_in_asked_at)
    WHERE still_in_asked_at IS NOT NULL;
