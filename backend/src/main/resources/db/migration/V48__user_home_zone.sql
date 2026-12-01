-- T59a (brief V-1, D-052.12): her zone for «Próximas cerca de ti». Only the centre of a city, never her real position:
-- the columns keep 2 decimals (~1 km), so whatever the client sends is rounded here too. Private: only she sees it.
ALTER TABLE user_profiles
    ADD COLUMN home_city varchar(50),
    ADD COLUMN home_lat  numeric(4, 2),
    ADD COLUMN home_lng  numeric(5, 2),
    ADD CONSTRAINT ck_user_profiles_home_zone CHECK (
        (home_city IS NULL AND home_lat IS NULL AND home_lng IS NULL)
        OR (home_city IS NOT NULL AND home_lat BETWEEN -90 AND 90 AND home_lng BETWEEN -180 AND 180));
