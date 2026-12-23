import i18n from '../../../i18n/index.js'
// Place search for the meeting point (D-024): Photon, a geocoder over OpenStreetMap data, called from the browser.
// No key; komoot's public instance is fine for the demo, with real traffic it must be self-hosted or replaced.

export const PHOTON_URL = 'https://photon.komoot.io/api/'
export const PLACES_LIMIT = 6

const join = (...parts) => parts.filter(Boolean).join(' ')

/**
 * One Photon GeoJSON feature -> { id, name, detail, city, province, country, latitude, longitude }; country is its ISO
 * code ('' if unknown) and province the county or, failing that, the state ('' if unknown).
 */
export function toPlace(feature) {
  const p = feature.properties || {}
  const [longitude, latitude] = feature.geometry?.coordinates || []
  const street = join(p.street, p.housenumber)
  const name = p.name || street || p.city || ''
  // A city found by itself is its own city; anything else belongs to the city (or the county, in the countryside)
  const city = p.type === 'city' ? p.name : p.city || p.district || p.county || ''
  const detail = [...new Set([street !== name && street, city !== name && city, p.state, p.country].filter(Boolean))].join(', ')
  return { id: `${p.osm_type}${p.osm_id}`, name, detail, city: city || '', ...region(p), latitude, longitude }
}

/** { province, country } of Photon properties: the county or the state, and the ISO code ('' when unknown). */
function region(p) {
  const country = /^[a-z]{2}$/i.test(p.countrycode || '') ? p.countrycode.toUpperCase() : ''
  return { province: p.county || p.state || '', country }
}

/**
 * Places matching `query`, ranked near `near` ({ latitude, longitude }) when given.
 * `layer` narrows them to one kind (`city`: towns, villages and cities). `signal` aborts a search the user has already
 * typed past.
 */
export async function searchPlaces(query, { near = null, layer = null, signal } = {}) {
  const params = new URLSearchParams({ q: query, limit: String(PLACES_LIMIT) })
  if (layer) params.set('layer', layer)
  if (near) {
    params.set('lat', String(near.latitude))
    params.set('lon', String(near.longitude))
  }
  const response = await fetch(`${PHOTON_URL}?${params}`, { signal })
  if (!response.ok) throw new Error(i18n.t("serviceErrors.places.search"))
  const data = await response.json()
  return (data.features || [])
    .map(toPlace)
    .filter((place) => place.name && Number.isFinite(place.latitude) && Number.isFinite(place.longitude))
}

export const PHOTON_REVERSE_URL = 'https://photon.komoot.io/reverse'

/**
 * Her zone from a position (T59b, D-052.12): the city around it and the CENTRE of that city, never the position
 * itself. The position goes to Photon rounded to 2 decimals (about 1 km), enough to know the city. Null when there is
 * no city there or Photon cannot locate it. Also its province and country (D-081: the place of a community).
 */
export async function zoneAt({ latitude, longitude }, { signal } = {}) {
  const near = { latitude: Number(latitude.toFixed(2)), longitude: Number(longitude.toFixed(2)) }
  const params = new URLSearchParams({ lat: String(near.latitude), lon: String(near.longitude), limit: '1' })
  const response = await fetch(`${PHOTON_REVERSE_URL}?${params}`, { signal })
  if (!response.ok) throw new Error(i18n.t("serviceErrors.places.city"))
  const [feature] = (await response.json()).features || []
  const p = feature?.properties || {}
  const city = cleanCity(p.type === 'city' ? p.name : p.city || p.town || p.village || p.county)
  if (!city) return null
  // Found as a city itself: its own point is its centre
  const [lng, lat] = feature.geometry?.coordinates || []
  if (p.type === 'city' && Number.isFinite(lat) && Number.isFinite(lng)) return { city, ...region(p), latitude: lat, longitude: lng }
  // Otherwise its centre, searched near her (Photon already has the rounded position): «Santiago» is not Chile
  const centre = await locateCity(city, { signal, near })
  return centre ? { city, ...region(p), ...centre } : null
}

/** A city name from Photon as the API takes it (2 to 50 characters, no control characters), or null. */
function cleanCity(name) {
  // eslint-disable-next-line no-control-regex
  const city = String(name ?? '').replace(/[\u0000-\u001f\u007f]/g, ' ').replace(/\s+/g, ' ').trim()
  return city.length >= 2 && city.length <= 50 ? city : null
}

// One lookup per city and page load: her profile city doesn't change while she fills the form
const cityCache = new Map()

/** Centre ({ latitude, longitude }) of the city called `name` (ranked near `near` when given), or null if Photon doesn't know it. */
export async function locateCity(name, { signal, near = null } = {}) {
  const key = `${name.trim().toLowerCase()}|${near ? `${near.latitude},${near.longitude}` : ''}`
  if (cityCache.has(key)) return cityCache.get(key)
  const params = new URLSearchParams({ q: name.trim(), limit: '1', layer: 'city' })
  if (near) {
    params.set('lat', String(near.latitude))
    params.set('lon', String(near.longitude))
  }
  const response = await fetch(`${PHOTON_URL}?${params}`, { signal })
  if (!response.ok) throw new Error(i18n.t("serviceErrors.places.locate"))
  const [feature] = (await response.json()).features || []
  const [longitude, latitude] = feature?.geometry?.coordinates || []
  const centre = Number.isFinite(latitude) && Number.isFinite(longitude) ? { latitude, longitude } : null
  cityCache.set(key, centre)
  return centre
}
