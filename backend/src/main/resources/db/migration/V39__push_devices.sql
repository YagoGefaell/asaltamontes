-- T42a: devices of a user that can receive push notifications (D-035, D-040).
-- token: the Expo push token (EXPO) or the endpoint URL of the browser's push subscription (WEB_PUSH). Either one is a
-- capability to push to that device, so it is never returned by the API. p256dh/auth: the keys of a Web Push
-- subscription (null for EXPO).
CREATE TABLE push_devices (
    id           bigserial     PRIMARY KEY,
    public_id    uuid          NOT NULL,
    user_id      bigint        NOT NULL,
    channel      varchar(20)   NOT NULL,
    token        varchar(1024) NOT NULL,
    p256dh       varchar(128),
    auth         varchar(128),
    platform     varchar(10)   NOT NULL,
    label        varchar(80),
    created_at   timestamptz   NOT NULL DEFAULT now(),
    last_used_at timestamptz   NOT NULL DEFAULT now(),
    CONSTRAINT fk_push_devices_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT ck_push_devices_channel CHECK (channel IN ('EXPO', 'WEB_PUSH')),
    CONSTRAINT ck_push_devices_platform CHECK (platform IN ('IOS', 'ANDROID', 'WEB')),
    CONSTRAINT ck_push_devices_web_keys CHECK (channel <> 'WEB_PUSH' OR (p256dh IS NOT NULL AND auth IS NOT NULL))
);

CREATE UNIQUE INDEX uk_push_devices_public_id ON push_devices (public_id);
-- One row per device and channel: registering again is an upsert, and a token that changes hands is reassigned
CREATE UNIQUE INDEX uk_push_devices_channel_token ON push_devices (channel, token);
-- The list of a user and the limit per user (least recently used out first)
CREATE INDEX idx_push_devices_user_last_used ON push_devices (user_id, last_used_at DESC, id DESC);
