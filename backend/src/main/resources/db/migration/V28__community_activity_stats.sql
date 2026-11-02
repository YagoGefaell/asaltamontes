-- T32a: recent activity of each community, refreshed by a scheduled job (never computed per request), used to rank
-- recommendations. One row per community WITH activity; no row means zero activity. Internal: no API, no public_id.
-- Numbering: this goes after V27 (T33a, #175), which is not merged yet. New objects only (BUG-049).

CREATE TABLE community_activity_stats (
    community_id  bigint       NOT NULL,
    posts_7d      integer      NOT NULL DEFAULT 0,
    events_30d    integer      NOT NULL DEFAULT 0,
    messages_7d   integer      NOT NULL DEFAULT 0,
    refreshed_at  timestamp(6) NOT NULL DEFAULT now(),
    CONSTRAINT pk_community_activity_stats PRIMARY KEY (community_id),
    CONSTRAINT fk_cas_community FOREIGN KEY (community_id) REFERENCES communities (id) ON DELETE CASCADE
);

-- The job counts the messages of the last 7 days of each community chat; the existing index is by (conversation, id)
CREATE INDEX idx_messages_conversation_sent ON messages (conversation_id, sent_at);
