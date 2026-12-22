-- T129: a private account defaults to her followers for her personal events. Only the setting: the events already
-- created keep their visibility.
UPDATE user_profiles SET event_visibility = 'FOLLOWERS'
WHERE is_public_profile = false AND event_visibility = 'PUBLIC';
