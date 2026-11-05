-- T37 / D-033: chats where only the staff writes ("Solo la moderación puede escribir").
-- ALL = every participant writes (what every chat did until now); STAFF = only the owner and moderators of the
-- community, the organizer of the event or the admins of a manual group. A constant default fills the existing rows
-- without rewriting the table (PostgreSQL 11+).
ALTER TABLE conversations ADD COLUMN write_mode varchar(10) NOT NULL DEFAULT 'ALL';
ALTER TABLE conversations ADD CONSTRAINT ck_conversations_write_mode CHECK (write_mode IN ('ALL', 'STAFF'));
