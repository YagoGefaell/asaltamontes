-- T55c (D-049): a member can mute a chat for 8 hours, a week or for good ("forever" is stored as 9999-12-31).
-- Muted: no push or in-app banner, unread shown in grey and left out of the header counter and the app icon badge.
-- Null for every existing row: nothing is muted. The column lives on the participation, so it goes with it.
-- timestamptz, as every Instant column (V12, V39): the moment does not depend on the time zone of the JVM or the session.
ALTER TABLE conversation_participants ADD COLUMN muted_until timestamptz;
