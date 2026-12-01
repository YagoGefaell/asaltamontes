-- T59a (brief V-1, D-052.12): her zone for «Próximas cerca de ti». One value (Yago, review of #398): the city of her profile
-- plus its centre, never her real position. The columns keep 2 decimals (~1 km), so whatever the client sends is rounded
-- here too. Private: neither the city nor its centre is shown to anybody else (Yago, 2026-12-01); it is only used inside
-- to suggest events, people and communities. Who wants to say where she is from writes it in her bio.
ALTER TABLE user_profiles
    ADD COLUMN home_lat  numeric(4, 2),
    ADD COLUMN home_lng  numeric(5, 2),
    ADD CONSTRAINT ck_user_profiles_home_zone CHECK (
        (home_lat IS NULL AND home_lng IS NULL)
        OR (city IS NOT NULL AND home_lat BETWEEN -90 AND 90 AND home_lng BETWEEN -180 AND 180));
