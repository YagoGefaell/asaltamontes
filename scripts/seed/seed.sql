-- Synthetic data for the load tests (T28). Run it through scripts/seed/seed.sh, which prepends the parameters:
--   scripts/seed/seed.sh seed | <psql of the target database>
--
-- Everything created here is identifiable and removable by scripts/seed/cleanup.sql:
--   * users:       email  lt_uNNNNN@loadtest.invalid   username  lt_uNNNNN
--   * communities: created by a seed user, slug lt-comunidad-NNN
--   * events:      organized by a seed user
-- It only INSERTs (never touches existing rows), runs in ONE transaction (all or nothing) and refuses to run twice.
-- Schema: Flyway V1..V31 (V27 does not exist). If a later migration adds a NOT NULL column to these tables, adapt it.
--
-- Parameters (psql variables; defaults below, override with LT_* in seed.sh):
--   n_users          accounts (all with the same password, see lt_password)           2000
--   n_pool           first accounts of the "pool" the k6 scripts log in with           200
--   n_communities    communities (the first chat_rooms are the chat rooms of k6)       100
--   chat_rooms       communities where the pool users chat (pool users spread out)     10
--   memberships      random memberships per account (plus owners and chat rooms)       4
--   n_events         events (+ 1 popular event for the burst of sign-ups)              500
--   n_messages       messages in the community chats                                   100000
--   n_follows        follows (random pairs)                                            20000
--   n_posts          posts                                                             5000
--   popular_capacity capacity of the popular event                                     60
--   popular_event_id public_id of the popular event (fixed, so k6 does not need to look it up)
--   lt_password      REQUIRED: plain password of every seed account (never written to the repo)

\set ON_ERROR_STOP on
\if :{?n_users}
\else
  \set n_users 2000
\endif
\if :{?n_pool}
\else
  \set n_pool 200
\endif
\if :{?n_communities}
\else
  \set n_communities 100
\endif
\if :{?chat_rooms}
\else
  \set chat_rooms 10
\endif
\if :{?memberships}
\else
  \set memberships 4
\endif
\if :{?n_events}
\else
  \set n_events 500
\endif
\if :{?n_messages}
\else
  \set n_messages 100000
\endif
\if :{?n_follows}
\else
  \set n_follows 20000
\endif
\if :{?n_posts}
\else
  \set n_posts 5000
\endif
\if :{?popular_capacity}
\else
  \set popular_capacity 60
\endif
\if :{?popular_event_id}
\else
  \set popular_event_id '018f0000-0000-7000-8000-00000000f001'
\endif
\if :{?lt_password}
\else
  \echo 'ERROR: lt_password is required (use scripts/seed/seed.sh)'
  \quit
\endif

-- Sensible limits: the pool needs non-pool accounts to own communities and events; the chat rooms are communities
SELECT least(:n_pool, :n_users / 2) AS pool,
       least(:chat_rooms, :n_communities) AS rooms,
       NOT EXISTS (SELECT 1 FROM pg_extension WHERE extname = 'pgcrypto') AS ext_new
\gset

BEGIN;
SET LOCAL synchronous_commit = off;

-- Not twice: clean up first
DO $$
BEGIN
  IF EXISTS (SELECT 1 FROM users WHERE email LIKE '%@loadtest.invalid') THEN
    RAISE EXCEPTION 'There is already seed data (@loadtest.invalid). Run scripts/seed/seed.sh cleanup first';
  END IF;
END $$;

-- bcrypt of the Spring default cost (10), computed ONCE with pgcrypto (dropped at the end if we created it)
CREATE EXTENSION IF NOT EXISTS pgcrypto;
CREATE TEMP TABLE lt_pw AS SELECT crypt(:'lt_password', gen_salt('bf', 10)) AS hash;

-- UUID v7 (D-021): 48 bits of milliseconds + version 7 + random. PostgreSQL 17 has no uuidv7() yet.
CREATE FUNCTION pg_temp.uuid7(ts timestamptz) RETURNS uuid LANGUAGE sql AS $$
  SELECT encode(
    set_bit(set_bit(
      overlay(uuid_send(gen_random_uuid()) PLACING substring(int8send((extract(epoch FROM ts) * 1000)::bigint) FROM 3) FROM 1 FOR 6),
      52, 1), 53, 1),
    'hex')::uuid
$$;

CREATE TEMP TABLE lt_city (n int PRIMARY KEY, city text, province text, lat double precision, lng double precision);
INSERT INTO lt_city VALUES
  (0, 'Madrid', 'Madrid', 40.4168, -3.7038), (1, 'Barcelona', 'Barcelona', 41.3874, 2.1686),
  (2, 'Valencia', 'Valencia', 39.4699, -0.3763), (3, 'Sevilla', 'Sevilla', 37.3891, -5.9845),
  (4, 'Bilbao', 'Bizkaia', 43.2630, -2.9350), (5, 'Granada', 'Granada', 37.1773, -3.5986),
  (6, 'Zaragoza', 'Zaragoza', 41.6488, -0.8891), (7, 'Vigo', 'Pontevedra', 42.2406, -8.7207),
  (8, 'Santander', 'Cantabria', 43.4623, -3.8099), (9, 'Jaca', 'Huesca', 42.5700, -0.5500);

-- ---------------------------------------------------------------- users and profiles
INSERT INTO users (username, password_hash, email, role, is_verified, created_at, terms_version, terms_accepted_at)
SELECT format('lt_u%s', lpad(i::text, 5, '0')),
       (SELECT hash FROM lt_pw),
       format('lt_u%s@loadtest.invalid', lpad(i::text, 5, '0')),
       'USER', true,
       now() - (random() * interval '90 days'),
       '2026-11-03', now()
FROM generate_series(1, :n_users) i
ORDER BY i;

CREATE TEMP TABLE lt_u AS
  SELECT row_number() OVER (ORDER BY id)::int AS rn, id FROM users WHERE email LIKE '%@loadtest.invalid';
CREATE UNIQUE INDEX ON lt_u (rn);

INSERT INTO user_profiles (user_id, full_name, bio, city, running_level, followers_count, following_count, is_public_profile)
SELECT u.id, format('Corredora de prueba %s', u.rn), 'Cuenta sintética de la prueba de carga',
       (SELECT city FROM lt_city WHERE n = u.rn % 10),
       (ARRAY['BEGINNER', 'INTERMEDIATE', 'ADVANCED', 'EXPERT'])[1 + u.rn % 4],
       0, 0, (u.rn % 10 <> 0)
FROM lt_u u;

-- ---------------------------------------------------------------- communities and members
-- Owners are NOT pool accounts (the pool only has plain members, so it can join/leave things freely)
CREATE TEMP TABLE lt_c (rn int PRIMARY KEY, id bigint, owner_rn int);
INSERT INTO communities (name, description, member_count, created_by_id, created_at, slug, public_id, visibility, city, province, chat_enabled)
SELECT format('Loadtest Comunidad %s', lpad(i::text, 3, '0')),
       'Comunidad sintética de la prueba de carga',
       0,
       (SELECT id FROM lt_u WHERE rn = :pool + 1 + ((i - 1) % (:n_users - :pool))),
       now() - (random() * interval '120 days'),
       format('lt-comunidad-%s', lpad(i::text, 3, '0')),
       pg_temp.uuid7(now() - (random() * interval '120 days')),
       CASE WHEN i % 10 = 0 AND i > :rooms THEN 'PRIVATE' ELSE 'PUBLIC' END,
       (SELECT city FROM lt_city WHERE n = i % 10), (SELECT province FROM lt_city WHERE n = i % 10),
       true
FROM generate_series(1, :n_communities) i
ORDER BY i;

INSERT INTO lt_c SELECT row_number() OVER (ORDER BY c.id)::int, c.id,
       (SELECT rn FROM lt_u WHERE id = c.created_by_id)
FROM communities c WHERE c.slug LIKE 'lt-comunidad-%';

INSERT INTO community_members (community_id, user_account_id, role, status, joined_at)
SELECT c.id, u.id, 'OWNER', 'ACTIVE', now() - interval '120 days'
FROM lt_c c JOIN lt_u u ON u.rn = c.owner_rn;

-- Pool accounts: each one in exactly ONE chat room (spread out, so a room has n_pool/rooms pool accounts)
INSERT INTO community_members (community_id, user_account_id, role, status, joined_at)
SELECT c.id, u.id, 'MEMBER', 'ACTIVE', now() - (random() * interval '60 days')
FROM lt_u u JOIN lt_c c ON c.rn = 1 + (u.rn - 1) % :rooms
WHERE u.rn <= :pool
ON CONFLICT (community_id, user_account_id) DO NOTHING;

-- Everybody: a few pseudo-random communities (duplicates are skipped by the unique key)
INSERT INTO community_members (community_id, user_account_id, role, status, joined_at)
SELECT c.id, u.id, 'MEMBER', 'ACTIVE', now() - (random() * interval '60 days')
FROM lt_u u CROSS JOIN generate_series(0, :memberships - 1) j
JOIN lt_c c ON c.rn = 1 + (u.rn * 13 + j * 37) % :n_communities
WHERE u.rn > :pool OR c.rn > :rooms
ON CONFLICT (community_id, user_account_id) DO NOTHING;

UPDATE communities c SET member_count = m.n
FROM (SELECT community_id, count(*) AS n FROM community_members GROUP BY community_id) m
WHERE m.community_id = c.id AND c.slug LIKE 'lt-comunidad-%';

-- Members with a position inside their community (to pick random members without a scan)
CREATE TEMP TABLE lt_m AS
  SELECT c.rn AS crn, cm.community_id, cm.user_account_id AS user_id, cm.joined_at,
         row_number() OVER (PARTITION BY cm.community_id ORDER BY cm.user_account_id)::int AS pos,
         count(*) OVER (PARTITION BY cm.community_id)::int AS cnt
  FROM community_members cm JOIN lt_c c ON c.id = cm.community_id;
CREATE UNIQUE INDEX ON lt_m (community_id, pos);

-- ---------------------------------------------------------------- community chats (as CommunityChatService creates them)
INSERT INTO conversations (chat_type, group_name, created_at, public_id, managed_by, managed_ref_id)
SELECT 'GROUP', c.name, c.created_at, pg_temp.uuid7(c.created_at), 'COMMUNITY', c.id
FROM communities c WHERE c.slug LIKE 'lt-comunidad-%';

CREATE TEMP TABLE lt_conv AS
  SELECT cv.id, cv.managed_ref_id AS community_id, row_number() OVER (ORDER BY cv.id)::int AS rn
  FROM conversations cv JOIN lt_c c ON c.id = cv.managed_ref_id WHERE cv.managed_by = 'COMMUNITY';
CREATE UNIQUE INDEX ON lt_conv (rn);

INSERT INTO conversation_participants (conversation_id, user_id, role, unread_count, joined_at)
SELECT cv.id, m.user_id, 'MEMBER', 0, m.joined_at
FROM lt_conv cv JOIN lt_m m ON m.community_id = cv.community_id;

-- Message history: random participant of the chat, time increasing with the id over the last 30 days
INSERT INTO messages (conversation_id, sender_id, content, sent_at, public_id, type)
SELECT cv.id, m.user_id,
       left(format('Mensaje de prueba %s: %s', g.i, repeat(md5(g.i::text) || ' ', 1 + g.i % 4)), 250),
       now() - interval '30 days' + (g.i::double precision / :n_messages) * interval '30 days',
       pg_temp.uuid7(now() - interval '30 days' + (g.i::double precision / :n_messages) * interval '30 days'),
       'USER'
FROM generate_series(1, :n_messages) g(i)
JOIN lt_conv cv ON cv.rn = 1 + g.i % :n_communities
JOIN lt_m m ON m.community_id = cv.community_id AND m.pos = 1 + (g.i * 7919) % m.cnt
ORDER BY g.i;

UPDATE conversations cv SET last_message = left(l.content, 100), last_message_at = l.sent_at, last_sender_id = l.sender_id
FROM (SELECT DISTINCT ON (conversation_id) conversation_id, content, sent_at, sender_id
      FROM messages WHERE conversation_id IN (SELECT id FROM lt_conv) ORDER BY conversation_id, id DESC) l
WHERE l.conversation_id = cv.id;

-- ---------------------------------------------------------------- follows and posts
INSERT INTO user_follow (follower_id, following_id, created_at)
SELECT f.id, t.id, now() - (random() * interval '60 days')
FROM generate_series(1, :n_follows) g(i)
JOIN lt_u f ON f.rn = 1 + g.i % :n_users
JOIN lt_u t ON t.rn = 1 + (g.i * 7 + g.i / :n_users * 101 + 1) % :n_users
WHERE f.id <> t.id
ON CONFLICT (follower_id, following_id) DO NOTHING;
-- The pool accounts follow people too (so their feed is never empty)
INSERT INTO user_follow (follower_id, following_id, created_at)
SELECT f.id, t.id, now()
FROM lt_u f CROSS JOIN generate_series(1, 20) j JOIN lt_u t ON t.rn = :pool + j * 3
WHERE f.rn <= :pool AND t.rn <= :n_users
ON CONFLICT (follower_id, following_id) DO NOTHING;

UPDATE user_profiles p SET following_count = x.n FROM (SELECT follower_id, count(*) n FROM user_follow GROUP BY 1) x
WHERE x.follower_id = p.user_id AND p.user_id IN (SELECT id FROM lt_u);
UPDATE user_profiles p SET followers_count = x.n FROM (SELECT following_id, count(*) n FROM user_follow GROUP BY 1) x
WHERE x.following_id = p.user_id AND p.user_id IN (SELECT id FROM lt_u);

INSERT INTO posts (public_id, author_id, community_id, body, like_count, comment_count, created_at)
SELECT pg_temp.uuid7(now() - (g.i::double precision / :n_posts) * interval '14 days'),
       a.id, NULL,
       left(format('Publicación de prueba %s. %s', g.i, repeat('Salida por la montaña, ', 1 + g.i % 5)), 500),
       0, 0, now() - interval '14 days' + (g.i::double precision / :n_posts) * interval '14 days'
FROM generate_series(1, :n_posts) g(i) JOIN lt_u a ON a.rn = 1 + (g.i * 31) % :n_users
ORDER BY g.i;

-- ---------------------------------------------------------------- events
-- With a community: organized by its owner. Without: by a non-pool account. 5% have no capacity.
CREATE TEMP TABLE lt_e (rn int PRIMARY KEY, id bigint, community_id bigint, organizer_id bigint, capacity int);
INSERT INTO events (title, description, type, status, starts_at, timezone, meeting_point_name, latitude, longitude, city,
                    distance_km, elevation_gain_m, level, capacity, attendee_count, visibility, community_id, organizer_id,
                    created_at, version, public_id, point_visibility, public_latitude, public_longitude)
SELECT format('Quedada loadtest %s', lpad(i::text, 4, '0')),
       'Evento sintético de la prueba de carga',
       (ARRAY['MEETUP', 'TRAINING', 'RACE', 'TRIP'])[1 + i % 4],
       'SCHEDULED',
       now() + interval '1 day' + (random() * interval '60 days'),
       'Europe/Madrid',
       'Punto de encuentro ' || i,
       ct.lat, ct.lng, ct.city,
       round((5 + (i * 7) % 35)::numeric, 1), 100 + (i * 37) % 1500,
       (ARRAY['BEGINNER', 'INTERMEDIATE', 'ADVANCED', 'EXPERT'])[1 + i % 4],
       CASE WHEN i % 20 = 0 THEN NULL ELSE 10 + (i * 7) % 91 END,
       0,
       CASE WHEN c.id IS NOT NULL AND (c.visibility = 'PRIVATE' OR i % 5 = 0) THEN 'COMMUNITY' ELSE 'PUBLIC' END,
       c.id,
       COALESCE(c.created_by_id, (SELECT id FROM lt_u WHERE rn = :pool + 1 + (i % (:n_users - :pool)))),
       now() - (random() * interval '20 days'), 0,
       pg_temp.uuid7(now() - (random() * interval '20 days')),
       -- T61 (V50): synthetic events show their point to everybody
       'EXACT', ct.lat, ct.lng
FROM generate_series(1, :n_events) i
JOIN lt_city ct ON ct.n = i % 10
LEFT JOIN communities c ON c.id = (SELECT id FROM lt_c WHERE rn = 1 + (i * 7) % :n_communities AND i % 5 <> 4)
ORDER BY i;

INSERT INTO lt_e
SELECT row_number() OVER (ORDER BY e.id)::int, e.id, e.community_id, e.organizer_id, e.capacity
FROM events e WHERE e.organizer_id IN (SELECT id FROM lt_u) AND e.title LIKE 'Quedada loadtest %';

-- The organizer goes; then 4..23 more people (capacity respected). With a community: from its members
INSERT INTO event_attendees (event_id, user_id, status, joined_at)
SELECT e.id, e.organizer_id, 'GOING', now() - interval '10 days' FROM lt_e e;
INSERT INTO event_attendees (event_id, user_id, status, joined_at)
SELECT e.id, COALESCE(m.user_id, u.id), 'GOING', now() - (random() * interval '10 days')
FROM lt_e e CROSS JOIN generate_series(1, 23) j
LEFT JOIN lt_m m ON e.community_id IS NOT NULL AND m.community_id = e.community_id AND m.pos = 1 + (e.rn * 131 + j * 977) % m.cnt
LEFT JOIN lt_u u ON e.community_id IS NULL AND u.rn = 1 + (e.rn * 131 + j * 977) % :n_users
WHERE j <= 4 + e.rn % 20 AND COALESCE(m.user_id, u.id) IS NOT NULL AND j < COALESCE(e.capacity, 1000)
ON CONFLICT (event_id, user_id) DO NOTHING;

-- The popular event of the burst of sign-ups: public, one organizer (not pool) and the rest free
INSERT INTO events (title, description, type, status, starts_at, timezone, meeting_point_name, latitude, longitude, city,
                    distance_km, elevation_gain_m, level, capacity, attendee_count, visibility, community_id, organizer_id,
                    created_at, version, public_id, point_visibility, public_latitude, public_longitude)
SELECT 'Quedada popular (loadtest)', 'Evento sintético para la ráfaga de inscripciones', 'RACE', 'SCHEDULED',
       now() + interval '14 days', 'Europe/Madrid', 'Plaza Mayor', 40.4155, -3.7074, 'Madrid',
       21.1, 900, 'INTERMEDIATE', :popular_capacity, 1, 'PUBLIC', NULL, u.id, now(), 0, :'popular_event_id'::uuid,
       'EXACT', 40.4155, -3.7074
FROM lt_u u WHERE u.rn = :pool + 1;
INSERT INTO event_attendees (event_id, user_id, status, joined_at)
SELECT e.id, e.organizer_id, 'GOING', now() FROM events e WHERE e.public_id = :'popular_event_id'::uuid;

UPDATE events e SET attendee_count = a.n
FROM (SELECT event_id, count(*) FILTER (WHERE status = 'GOING') AS n FROM event_attendees GROUP BY event_id) a
WHERE a.event_id = e.id AND e.organizer_id IN (SELECT id FROM lt_u);

-- ---------------------------------------------------------------- finish
\if :ext_new
DROP EXTENSION pgcrypto;
\endif
COMMIT;

ANALYZE;

SELECT (SELECT count(*) FROM users WHERE email LIKE '%@loadtest.invalid') AS users,
       (SELECT count(*) FROM communities WHERE slug LIKE 'lt-comunidad-%') AS communities,
       (SELECT count(*) FROM community_members cm JOIN communities c ON c.id = cm.community_id WHERE c.slug LIKE 'lt-comunidad-%') AS memberships,
       (SELECT count(*) FROM events WHERE organizer_id IN (SELECT id FROM users WHERE email LIKE '%@loadtest.invalid')) AS events,
       (SELECT count(*) FROM messages WHERE sender_id IN (SELECT id FROM users WHERE email LIKE '%@loadtest.invalid')) AS messages,
       (SELECT count(*) FROM user_follow WHERE follower_id IN (SELECT id FROM users WHERE email LIKE '%@loadtest.invalid')) AS follows,
       (SELECT count(*) FROM posts WHERE author_id IN (SELECT id FROM users WHERE email LIKE '%@loadtest.invalid')) AS posts;
