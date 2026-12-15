-- T59c (V-2): when an event was published, to place its card in the home feed. A draft has none; publishing it later sets
-- it then, not when the draft was written. The ones already published (or cancelled after it) take their creation time:
-- the drafts of T57b are recent and the ones moved back to draft by V47 are drafts now, so nothing better is known.
ALTER TABLE events ADD COLUMN published_at timestamp(6) with time zone;

UPDATE events SET published_at = created_at WHERE status <> 'DRAFT';

-- The feed asks, page by page, for the published events of her communities and of the people she follows, newest
-- published first: one index per source, only over published events.
CREATE INDEX idx_events_community_published_at ON events (community_id, published_at DESC)
    WHERE status = 'SCHEDULED' AND community_id IS NOT NULL;
CREATE INDEX idx_events_organizer_published_at ON events (organizer_id, published_at DESC)
    WHERE status = 'SCHEDULED';
