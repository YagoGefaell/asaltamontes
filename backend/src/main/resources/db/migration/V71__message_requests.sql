-- T130a (D-083): a private chat from a stranger reaches her as a request. The state is hers, on her participation:
--   PENDING  she has not decided yet (out of her chat list, counted apart, no unread, no push per message);
--   DELETED  she deleted it (out of every list; whoever sent it cannot write again for 30 days and is not told).
-- request_at: when the request started (PENDING) or when she deleted it (DELETED); same clock and type as
-- messages.sent_at, which it is compared with (the one message allowed per request).
-- request_message_sent: whoever sent a PENDING request already used her one message. A flag and not a count of her
-- messages, so deleting her message does not give it back.
-- Existing chats keep NULL in both: they stay as they are, accepted (rule 10).
ALTER TABLE conversation_participants
    ADD COLUMN request_state varchar(10),
    ADD COLUMN request_at    timestamp(6),
    ADD COLUMN request_message_sent boolean NOT NULL DEFAULT false,
    ADD CONSTRAINT ck_conversation_participants_request_state
        CHECK (request_state IS NULL OR request_state IN ('PENDING', 'DELETED')),
    ADD CONSTRAINT ck_conversation_participants_request_at
        CHECK ((request_state IS NULL) = (request_at IS NULL));

-- Her pending requests (list and count): few rows, so a partial index
CREATE INDEX idx_conversation_participants_pending_requests
    ON conversation_participants (user_id) WHERE request_state = 'PENDING';
