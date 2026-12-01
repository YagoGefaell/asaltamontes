-- T62a (brief A-3): «Puede que sí». She has not decided: no place, no chat, no 2 h reminder (the 24 h one, yes, so she
-- decides), counted apart from those going.
ALTER TABLE event_attendees DROP CONSTRAINT ck_event_attendees_status;
ALTER TABLE event_attendees ADD CONSTRAINT ck_event_attendees_status CHECK (status IN ('GOING', 'WAITLIST', 'MAYBE', 'CANCELLED'));
