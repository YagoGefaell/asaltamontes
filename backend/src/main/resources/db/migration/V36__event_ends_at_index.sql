-- BUG-128: listings keep the events that started and are not over yet, so the date filter is
-- (ends_at >= now OR (ends_at IS NULL AND starts_at >= now - default duration)). The second branch uses
-- idx_events_starts_at; this partial index serves the first one (only the events with an end time are in it).
CREATE INDEX idx_events_ends_at ON events (ends_at) WHERE ends_at IS NOT NULL;
