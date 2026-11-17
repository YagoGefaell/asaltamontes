-- T45a (D-041): kind of account. PERSON is every normal account (all the existing ones); STAFF is the hidden technical
-- administration account created by the deployment (never from the web).
ALTER TABLE users ADD COLUMN account_type varchar(10) NOT NULL DEFAULT 'PERSON';
ALTER TABLE users ADD CONSTRAINT ck_users_account_type CHECK (account_type IN ('PERSON', 'STAFF'));
