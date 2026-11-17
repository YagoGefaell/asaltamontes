-- T46b: the administration user list searches by prefix of the display name as well as of the username (the username
-- already has idx_users_username_trgm, V2). Same technique: lower(...) LIKE 'q%' served by a trigram index.
CREATE INDEX idx_user_profiles_full_name_trgm ON user_profiles USING gin (lower(full_name) gin_trgm_ops);
