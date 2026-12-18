// T111 (Q-3): the map opens on the events and not on half of Europe with a tiny pin in a corner.
// Leaflet-free on purpose: it runs before the lazily loaded map does.

/** Closest zoom when framing the events: with one or two close together, streets are still readable. */
export const FRAME_MAX_ZOOM = 13
/** Zoom around her zone when there are no events: her town and its surroundings. */
export const HOME_ZOOM = 10

/**
 * First view of the events map. `points` ({ latitude, longitude }) are the events found in the default view; `home`
 * is her zone ({ latitude, longitude } or null). Returns the box of the points (`bounds`, south-west and north-east
 * corners, with `maxZoom`), else her zone (`center` and `zoom`), else null: keep the default view of Spain.
 */
export function frameFor(points, home) {
  const located = points.filter((p) => Number.isFinite(p?.latitude) && Number.isFinite(p?.longitude))
  if (located.length > 0) {
    const lats = located.map((p) => p.latitude)
    const lngs = located.map((p) => p.longitude)
    return {
      bounds: [[Math.min(...lats), Math.min(...lngs)], [Math.max(...lats), Math.max(...lngs)]],
      maxZoom: FRAME_MAX_ZOOM,
    }
  }
  if (Number.isFinite(home?.latitude) && Number.isFinite(home?.longitude)) {
    return { center: [home.latitude, home.longitude], zoom: HOME_ZOOM }
  }
  return null
}
