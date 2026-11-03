-- Removes ALL the data of the load tests (T28): the seed accounts (email @loadtest.invalid), what they own
-- (communities, events, their chats) and everything they created during the test (messages, sign-ups, sessions,
-- notifications...). Real accounts and their data are not touched.
--   scripts/seed/seed.sh cleanup | <psql of the target database>
--
-- One transaction (all or nothing). Run it with the backend STOPPED if you can (an open WebSocket could write while
-- deleting); with it running it also works, but a late message can make it fail: run it again.
-- The sequences (ids) are not rewound; for a database empty "as new" use scripts/seed/seed.sh wipe.

\set ON_ERROR_STOP on
BEGIN;

CREATE TEMP TABLE lt_users AS SELECT id FROM users WHERE email LIKE '%@loadtest.invalid';
CREATE TEMP TABLE lt_comm AS SELECT id FROM communities WHERE created_by_id IN (SELECT id FROM lt_users);
CREATE TEMP TABLE lt_ev AS SELECT id FROM events WHERE organizer_id IN (SELECT id FROM lt_users);
-- Chats of the seed communities and events, plus any conversation created by a seed account
CREATE TEMP TABLE lt_conv AS
  SELECT id FROM conversations
  WHERE (managed_by = 'COMMUNITY' AND managed_ref_id IN (SELECT id FROM lt_comm))
     OR (managed_by = 'EVENT' AND managed_ref_id IN (SELECT id FROM lt_ev))
     OR created_by_id IN (SELECT id FROM lt_users);

DELETE FROM messages WHERE conversation_id IN (SELECT id FROM lt_conv) OR sender_id IN (SELECT id FROM lt_users);
DELETE FROM conversation_participants WHERE conversation_id IN (SELECT id FROM lt_conv) OR user_id IN (SELECT id FROM lt_users);
UPDATE conversations SET last_sender_id = NULL WHERE last_sender_id IN (SELECT id FROM lt_users);
DELETE FROM conversations WHERE id IN (SELECT id FROM lt_conv);

DELETE FROM event_attendees WHERE event_id IN (SELECT id FROM lt_ev) OR user_id IN (SELECT id FROM lt_users);
DELETE FROM events WHERE id IN (SELECT id FROM lt_ev);

DELETE FROM user_follow WHERE follower_id IN (SELECT id FROM lt_users) OR following_id IN (SELECT id FROM lt_users);
-- Posts, comments, likes, notifications, sessions, tokens, blocks, reports, join requests, mutes, moderation log and
-- community statistics go with their user or community (ON DELETE CASCADE).
DELETE FROM community_members WHERE community_id IN (SELECT id FROM lt_comm) OR user_account_id IN (SELECT id FROM lt_users);
DELETE FROM communities WHERE id IN (SELECT id FROM lt_comm);
DELETE FROM media WHERE owner_id IN (SELECT id FROM lt_users);
DELETE FROM user_profiles WHERE user_id IN (SELECT id FROM lt_users);
DELETE FROM users WHERE id IN (SELECT id FROM lt_users);

COMMIT;

SELECT (SELECT count(*) FROM users WHERE email LIKE '%@loadtest.invalid') AS seed_users_left,
       (SELECT count(*) FROM communities WHERE slug LIKE 'lt-comunidad-%') AS seed_communities_left,
       (SELECT count(*) FROM users) AS users_total,
       (SELECT count(*) FROM messages) AS messages_total;
-- If the load test uploaded images, the files are not in this database: see docs/ai/load-testing.md
