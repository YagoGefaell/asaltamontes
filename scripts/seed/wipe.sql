-- Leaves the database EMPTY "as new": every table of the application, with the sequences rewound. Keeps the schema and
-- flyway_schema_history, so the backend starts again without migrating. THIS DELETES REAL ACCOUNTS TOO.
--   scripts/seed/seed.sh wipe | <psql of the target database>
--
-- Only for the public demo server BEFORE inviting anybody (T07c4): afterwards you create the admin account again.
-- Run it with the backend STOPPED (see docs/ai/load-testing.md).
-- It refuses to run unless the variable i_know_this_deletes_everything is 'yes' (seed.sh wipe sets it only if you
-- pass LT_CONFIRM_WIPE=yes).

\set ON_ERROR_STOP on
\if :{?i_know_this_deletes_everything}
\else
  \echo 'ERROR: use scripts/seed/seed.sh wipe with LT_CONFIRM_WIPE=yes'
  \quit
\endif
SELECT (:'i_know_this_deletes_everything' = 'yes') AS confirmed \gset
\if :confirmed
\else
  \echo 'ERROR: not confirmed, nothing deleted'
  \quit
\endif

BEGIN;
DO $$
DECLARE tables text;
BEGIN
  SELECT string_agg(format('%I.%I', schemaname, tablename), ', ') INTO tables
  FROM pg_tables
  WHERE schemaname = 'public' AND tablename <> 'flyway_schema_history';
  EXECUTE 'TRUNCATE TABLE ' || tables || ' RESTART IDENTITY CASCADE';
END $$;
COMMIT;

SELECT (SELECT count(*) FROM users) AS users, (SELECT count(*) FROM communities) AS communities,
       (SELECT count(*) FROM messages) AS messages, (SELECT count(*) FROM flyway_schema_history) AS migrations_kept;
