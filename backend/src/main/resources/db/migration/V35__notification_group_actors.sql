-- BUG-109: every actor of a grouped notification, not only the latest 3 (payload.recentActorIds), so the total
-- shown to the recipient can leave out the ones she blocked (or who blocked her) at read time.
CREATE TABLE notification_actors (
    notification_id bigint NOT NULL,
    actor_id        bigint NOT NULL,
    CONSTRAINT pk_notification_actors PRIMARY KEY (notification_id, actor_id),
    CONSTRAINT fk_notification_actors_notification FOREIGN KEY (notification_id) REFERENCES notifications (id) ON DELETE CASCADE,
    CONSTRAINT fk_notification_actors_actor FOREIGN KEY (actor_id) REFERENCES users (id) ON DELETE CASCADE
);

CREATE INDEX idx_notification_actors_actor ON notification_actors (actor_id);

-- Groups that already exist only know their latest actors; the older ones can no longer be told apart.
INSERT INTO notification_actors (notification_id, actor_id)
SELECT DISTINCT n.id, CAST(x.id AS bigint)
FROM notifications n
CROSS JOIN LATERAL jsonb_array_elements_text(CASE WHEN jsonb_typeof(n.payload->'recentActorIds') = 'array' THEN n.payload->'recentActorIds' ELSE '[]'::jsonb END) AS x(id)
JOIN users u ON u.id = CAST(x.id AS bigint)
WHERE jsonb_typeof(n.payload->'recentActorIds') = 'array';
