-- T65c (D-052.6): the general chat of each community is archived read only. Nothing is migrated or deleted: its
-- participants keep reading the history, nobody writes, and it leaves the chat list, the unread counters and push.
-- New column and constraint only; nothing that existed before Flyway is altered (BUG-049).

ALTER TABLE conversations ADD COLUMN archived_at timestamp(6);

UPDATE conversations SET archived_at = now() WHERE managed_by = 'COMMUNITY';

-- What was unread there stops counting (the counters already left out of the queries, and this keeps them honest)
UPDATE conversation_participants p SET unread_count = 0
FROM conversations c
WHERE c.id = p.conversation_id AND c.managed_by = 'COMMUNITY' AND p.unread_count <> 0;

-- No community chat is live again: the application no longer creates them, and this makes it a rule
ALTER TABLE conversations ADD CONSTRAINT ck_conversations_community_archived
    CHECK (managed_by <> 'COMMUNITY' OR archived_at IS NOT NULL);
