-- T42d: push settings that are not a notification type. A missing row means both switches are on.
-- chat_messages: push for new chat messages (they are not notifications, so notification_preferences does not apply).
-- show_preview: the lock screen shows the start of the message; off, it only says there is a new message.
CREATE TABLE push_preferences (
    user_id       bigint  PRIMARY KEY,
    chat_messages boolean NOT NULL DEFAULT true,
    show_preview  boolean NOT NULL DEFAULT true,
    CONSTRAINT fk_push_preferences_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);
