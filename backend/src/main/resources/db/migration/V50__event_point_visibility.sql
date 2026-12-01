-- T61 (brief §4, S-2, D-052.17): the exact meeting point or only an approximate zone until she joins.
-- point_visibility: EXACT for the events signed by a verified community; APPROXIMATE for the rest unless the organizer
-- shows it. public_latitude/public_longitude: where the event is placed for whoever may not see the exact point. With
-- EXACT it is the point itself; with APPROXIMATE, a centre at most 500 m away drawn at random ONCE (stored, so it cannot
-- be averaged over requests, and not derived from the public id, which anyone could reverse). Lists, map and search
-- filter on these, so a small box cannot be used to find the exact point either.
ALTER TABLE events ADD COLUMN point_visibility varchar(12) NOT NULL DEFAULT 'APPROXIMATE';
ALTER TABLE events ADD CONSTRAINT ck_events_point_visibility CHECK (point_visibility IN ('EXACT', 'APPROXIMATE'));
ALTER TABLE events ADD COLUMN public_latitude double precision;
ALTER TABLE events ADD COLUMN public_longitude double precision;

UPDATE events e SET point_visibility = 'EXACT'
FROM communities c
WHERE c.id = e.community_id AND e.hosted_by_community AND c.verified_at IS NOT NULL;

UPDATE events SET public_latitude = latitude, public_longitude = longitude
WHERE point_visibility = 'EXACT' AND latitude IS NOT NULL;

-- Uniform in a disc of 500 m around the point: angle a, distance 500 * sqrt(u). 111320 m per degree of latitude.
UPDATE events SET
    public_latitude = latitude + o.d * cos(o.a) / 111320.0,
    public_longitude = longitude + o.d * sin(o.a) / (111320.0 * greatest(cos(radians(latitude)), 0.01))
FROM (SELECT id, 2 * pi() * random() AS a, 500 * sqrt(random()) AS d FROM events) o
WHERE o.id = events.id AND events.point_visibility = 'APPROXIMATE' AND events.latitude IS NOT NULL;

UPDATE events SET public_latitude = least(90, greatest(-90, public_latitude)),
                  public_longitude = CASE WHEN public_longitude > 180 THEN public_longitude - 360
                                          WHEN public_longitude < -180 THEN public_longitude + 360
                                          ELSE public_longitude END
WHERE public_latitude IS NOT NULL;

-- Every point has its public centre (security review of T61): a row without one would hide the point even from those going
ALTER TABLE events ADD CONSTRAINT ck_events_public_point
    CHECK ((latitude IS NULL) = (public_latitude IS NULL) AND (longitude IS NULL) = (public_longitude IS NULL));

-- The map box and the «cerca de ti» circle now look at the public centre; the exact one is no longer filtered on
DROP INDEX IF EXISTS idx_events_coordinates;
CREATE INDEX idx_events_public_coordinates ON events (public_latitude, public_longitude) WHERE public_latitude IS NOT NULL;
