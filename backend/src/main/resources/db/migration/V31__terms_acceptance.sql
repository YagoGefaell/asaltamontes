-- T25c: which version of the terms each account accepted at sign-up, and when.
-- Existing accounts keep NULL (they signed up before there was a text to accept; re-acceptance is after the demo).
ALTER TABLE users ADD COLUMN terms_version     varchar(32);
ALTER TABLE users ADD COLUMN terms_accepted_at timestamptz;
