-- T86a (D-069): she can close the «Primeros pasos» card on Home. It is remembered here, not in the browser, so it does
-- not come back on another device. New nullable column only: existing users have not closed it.
ALTER TABLE user_profiles ADD COLUMN first_steps_dismissed_at timestamp(6);
