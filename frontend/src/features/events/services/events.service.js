import { apiClient } from '../../../lib/api-client.js'

export const EVENTS_PAGE_SIZE = 20
// Keeps the API's field errors (error.errors) so the form can show them next to each field
function apiError(error, fallback) {
  const wrapped = new Error(error.message || fallback)
  wrapped.status = error.status
  wrapped.errors = error.errors
  return wrapped
}

function toPage(response, fallbackPage) {
  return {
    items: Array.isArray(response?.content) ? response.content : [],
    hasMore: response?.last === false,
    page: Number.isInteger(response?.number) ? response.number : fallbackPage,
  }
}

// Query string of GET /api/events; only the filters that have a value are sent (T15c)
export function buildEventsQuery({ page = 0, from, to, type, city, q, mine, followedBy, bounds, size = EVENTS_PAGE_SIZE } = {}) {
  const params = new URLSearchParams({ page: String(page), size: String(size) })
  if (from) params.set('from', from)
  if (to) params.set('to', to)
  if (type) params.set('type', type)
  if (city && city.trim()) params.set('city', city.trim())
  if (q && q.trim().length >= 2) params.set('q', q.trim().slice(0, 80)) // the API accepts 2 to 80 characters
  if (mine) params.set('attending', 'me')
  if (followedBy) params.set('followedBy', 'me')
  if (bounds) {
    params.set('minLat', String(bounds.minLat))
    params.set('maxLat', String(bounds.maxLat))
    params.set('minLng', String(bounds.minLng))
    params.set('maxLng', String(bounds.maxLng))
  }
  return params
}

// The API rejects boxes outside the world, and a zoomed-out or wrapped map can report them
const clamp = (n, min, max) => Math.min(max, Math.max(min, n))
const round = (n) => Math.round(n * 1e5) / 1e5

/** Bounding box of the API from the corners of the visible map area. */
export function toBounds({ south, west, north, east }) {
  return {
    minLat: round(clamp(south, -90, 90)),
    maxLat: round(clamp(north, -90, 90)),
    minLng: round(clamp(west, -180, 180)),
    maxLng: round(clamp(east, -180, 180)),
  }
}

// -------- SEARCH EVENTS --------
export async function getEventsRequest(filters = {}) {
  try {
    const response = await apiClient.get(`/api/events?${buildEventsQuery(filters)}`)
    return toPage(response, filters.page ?? 0)
  } catch (error) {
    throw new Error(error.message || 'Error obteniendo quedadas')
  }
}

// -------- EVENTS ANOTHER USER ORGANIZES (T31b) --------
// Only what she organizes and the caller can see; never her attendance
export async function getUserEventsRequest(username, { page = 0, size = EVENTS_PAGE_SIZE, from } = {}) {
  try {
    const params = new URLSearchParams({ page: String(page), size: String(size) })
    if (from) params.set('from', from)
    const response = await apiClient.get(`/api/users/${encodeURIComponent(username)}/events?${params}`)
    return toPage(response, page)
  } catch (error) {
    throw new Error(error.message || 'Error obteniendo sus quedadas')
  }
}

// T90 (D-072): the events she went to, most recent first; only for herself and her friends (403 for the rest)
export async function getUserAttendedEventsRequest(username, { page = 0, size = EVENTS_PAGE_SIZE } = {}) {
  try {
    const params = new URLSearchParams({ page: String(page), size: String(size) })
    const response = await apiClient.get(`/api/users/${encodeURIComponent(username)}/events/attended?${params}`)
    return toPage(response, page)
  } catch (error) {
    throw new Error(error.message || 'Error obteniendo sus quedadas')
  }
}

// How far back «her last event» is looked for (T64a)
export const LAST_EVENT_DAYS = 90

/**
 * Her last event (T64a), with every field (GET /api/events/{id}): the latest one that has started in the last
 * LAST_EVENT_DAYS days or, without one, her next one. Null if she has none. The listing is oldest first, so the
 * latest is read as the last page of size 1.
 */
export async function getMyLastEventRequest(username, now = new Date()) {
  const path = `/api/users/${encodeURIComponent(username)}/events`
  const query = (params) => apiClient.get(`${path}?${new URLSearchParams({ size: '1', ...params })}`)
  const since = new Date(now.getTime() - LAST_EVENT_DAYS * 86400000).toISOString()
  const past = await query({ from: since, to: now.toISOString(), page: '0' })
  const total = Number.isInteger(past?.totalElements) ? past.totalElements : 0
  let last
  if (total > 1) last = (await query({ from: since, to: now.toISOString(), page: String(total - 1) }))?.content?.[0]
  else if (total === 1) last = past.content?.[0]
  else last = (await query({ from: now.toISOString(), page: '0' }))?.content?.[0]
  return last ? getEventRequest(last.id) : null
}

// Pins per request: the map shows the soonest ones of the area and asks to zoom in for the rest
export const MAP_EVENTS_LIMIT = 50

// -------- SEARCH EVENTS IN AN AREA (map view) --------
// One request, same filters as the list. `total` is how many exist in the area (more than `items` when capped).
export async function getEventsInBoundsRequest(bounds, filters = {}) {
  try {
    const params = buildEventsQuery({ ...filters, bounds, page: 0, size: MAP_EVENTS_LIMIT })
    const response = await apiClient.get(`/api/events?${params}`)
    const items = Array.isArray(response?.content) ? response.content : []
    return { items, total: Number.isInteger(response?.totalElements) ? response.totalElements : items.length }
  } catch (error) {
    throw new Error(error.message || 'Error obteniendo quedadas del mapa')
  }
}

// -------- GET EVENT --------
export const UPCOMING_NEAR_LIMIT = 10

/**
 * «Próximas cerca de ti» (T59a/T59b): { events, days, radiusKm }. radiusKm is null when she has no zone and only the
 * events of her communities count.
 */
export async function getUpcomingNearRequest({ limit = UPCOMING_NEAR_LIMIT } = {}) {
  try {
    return await apiClient.get(`/api/events/upcoming-near?limit=${limit}`)
  } catch (error) {
    throw new Error(error.message || 'Error obteniendo las próximas quedadas')
  }
}

// T78: published events she can see near that place and time (≤ 1 km, ± 1 h, at most 3), the closest in time first
export async function getSimilarEventsRequest({ startsAt, latitude, longitude }) {
  const params = new URLSearchParams({ startsAt, lat: String(latitude), lng: String(longitude) })
  try {
    const list = await apiClient.get(`/api/events/similar?${params}`)
    return Array.isArray(list) ? list : []
  } catch (error) {
    throw new Error(error.message || 'Error buscando quedadas parecidas')
  }
}

// T69a: where she came from to an event (EVENT_ORIGINS), sent with the requests the app already makes; measured by the server
function withOrigin(path, origin) {
  return origin ? `${path}?origin=${encodeURIComponent(origin)}` : path
}

/** `origin` only on the first load of the page: that is the view that is measured, not the reloads of its data. */
export async function getEventRequest(eventId, { origin } = {}) {
  try {
    return await apiClient.get(withOrigin(`/api/events/${encodeURIComponent(eventId)}`, origin))
  } catch (error) {
    throw new Error(error.message || 'Error obteniendo la quedada')
  }
}

// -------- JOIN / LEAVE --------
// Both return the updated event (myStatus GOING / WAITLIST / CANCELLED)
export async function joinEventRequest(eventId, origin) {
  try {
    return await apiClient.post(withOrigin(`/api/events/${encodeURIComponent(eventId)}/join`, origin), {})
  } catch (error) {
    throw new Error(error.message || 'Error al apuntarte a la quedada')
  }
}

/** «Puede que sí» (T62a): no place, no chat; counted apart in maybeCount. From GOING it frees her place. */
export async function maybeEventRequest(eventId, origin) {
  try {
    return await apiClient.post(withOrigin(`/api/events/${encodeURIComponent(eventId)}/maybe`, origin), {})
  } catch (error) {
    throw new Error(error.message || 'Error al marcar «Puede que sí»')
  }
}

export async function leaveEventRequest(eventId, origin) {
  try {
    return await apiClient.post(withOrigin(`/api/events/${encodeURIComponent(eventId)}/leave`, origin), {})
  } catch (error) {
    throw new Error(error.message || 'Error al salir de la quedada')
  }
}

/** T69a: she shared the link (channel NATIVE, COPY or WHATSAPP). Only a measure: it never fails for her. */
export async function eventSharedRequest(eventId, channel) {
  try {
    await apiClient.post(`/api/events/${encodeURIComponent(eventId)}/shared?channel=${encodeURIComponent(channel)}`, {})
  } catch {
    // Nothing to tell her: the link was shared all the same
  }
}

// -------- ATTENDANCE (T79, D-063) --------
/** «¿Fuiste?»: her own answer. Returns the updated event (myAttended, attendedCount). */
export async function markMyAttendanceRequest(eventId, attended) {
  try {
    return await apiClient.put(`/api/events/${encodeURIComponent(eventId)}/attendance`, { attended })
  } catch (error) {
    throw new Error(error.message || 'No se ha podido guardar tu respuesta')
  }
}

/** The organizer (or the captains of a signed event) marks whether someone went. No body back. */
export async function markAttendanceRequest(eventId, username, attended) {
  try {
    await apiClient.put(
      `/api/events/${encodeURIComponent(eventId)}/attendees/${encodeURIComponent(username)}/attendance`, { attended },
    )
  } catch (error) {
    throw new Error(error.message || 'No se ha podido guardar la asistencia')
  }
}

/** T87 (D-067.1): the organizer chooses the host among the people going (or herself); null leaves it without one. Returns the event. */
export async function setEventHostRequest(eventId, username) {
  try {
    return await apiClient.put(`/api/events/${encodeURIComponent(eventId)}/host`, { username: username || null })
  } catch (error) {
    throw new Error(error.message || 'No se ha podido cambiar la anfitriona')
  }
}

/** T88: «Avisar a las apuntadas»: a template (PLACE, RAIN, DELAY) and an optional line. Returns { remaining }. */
export async function sendEventNoticeRequest(eventId, template, note) {
  try {
    return await apiClient.post(`/api/events/${encodeURIComponent(eventId)}/notices`, { template, note: note?.trim() || null })
  } catch (error) {
    throw new Error(error.message || 'No se ha podido enviar el aviso')
  }
}

/** T79c: the celebrated events that still wait for her «¿Fuiste?» (at most 3). */
export async function getPendingAttendanceRequest() {
  try {
    const list = await apiClient.get('/api/events/attendance/pending')
    return Array.isArray(list) ? list : []
  } catch (error) {
    throw new Error(error.message || 'Error obteniendo las quedadas por contestar')
  }
}

// -------- CANCEL --------
// Organizer or community staff; returns the updated event (status CANCELLED). The reason is optional (max 500).
export async function cancelEventRequest(eventId, reason) {
  try {
    const trimmed = reason?.trim()
    return await apiClient.post(`/api/events/${encodeURIComponent(eventId)}/cancel`, trimmed ? { reason: trimmed } : {})
  } catch (error) {
    throw new Error(error.message || 'No se ha podido cancelar la quedada')
  }
}

// -------- SERIES (T80) --------
// From any occurrence of a series; each returns that occurrence (series.member says whether she goes to all).
// «Apuntarme a todas»: every occurrence still to start (or its waitlist when full) and the ones to come
export async function joinSeriesRequest(eventId) {
  try {
    return await apiClient.post(`/api/events/${encodeURIComponent(eventId)}/series/join`, {})
  } catch (error) {
    throw new Error(error.message || 'No se ha podido apuntarte a todas')
  }
}

// Out of the series and of every occurrence still to start; 204 (null) when a block hides the event
export async function leaveSeriesRequest(eventId) {
  try {
    return await apiClient.post(`/api/events/${encodeURIComponent(eventId)}/series/leave`, {})
  } catch (error) {
    throw new Error(error.message || 'No se ha podido salir de la serie')
  }
}

// T80c: «Sí» to «¿Sigues en la serie?» («Salir» is leaveSeriesRequest)
export async function staySeriesRequest(eventId) {
  try {
    return await apiClient.post(`/api/events/${encodeURIComponent(eventId)}/series/stay`, {})
  } catch (error) {
    throw new Error(error.message || 'No se ha podido guardar tu respuesta')
  }
}

// Organizer or community staff: no more occurrences, and the ones still to start are cancelled
export async function cancelSeriesRequest(eventId, reason) {
  try {
    const trimmed = reason?.trim()
    return await apiClient.post(`/api/events/${encodeURIComponent(eventId)}/series/cancel`, trimmed ? { reason: trimmed } : {})
  } catch (error) {
    throw new Error(error.message || 'No se ha podido cancelar la serie')
  }
}

// -------- PUBLISH (T57b) --------
// Publishes a draft. Without meeting point, distance, level or terrain the backend answers 422 and its message says
// what is missing («Falta: punto en el mapa, terreno»).
export async function publishEventRequest(eventId) {
  try {
    return await apiClient.post(`/api/events/${encodeURIComponent(eventId)}/publish`, {})
  } catch (error) {
    throw new Error(error.message || 'No se ha podido publicar la quedada')
  }
}

// Her drafts (T57b), soonest first: { items, hasMore, page }
export async function getMyDraftsRequest({ page = 0, size = EVENTS_PAGE_SIZE } = {}) {
  try {
    const response = await apiClient.get(`/api/events/drafts?page=${page}&size=${size}`)
    return {
      items: Array.isArray(response?.content) ? response.content : [],
      hasMore: response?.last === false,
      page,
    }
  } catch (error) {
    throw new Error(error.message || 'No se han podido cargar tus borradores')
  }
}

// -------- ATTENDEES --------
export async function getEventAttendeesRequest(eventId, { status = 'GOING', page = 0, size = EVENTS_PAGE_SIZE } = {}) {
  try {
    const params = new URLSearchParams({ status, page: String(page), size: String(size) })
    const response = await apiClient.get(`/api/events/${encodeURIComponent(eventId)}/attendees?${params}`)
    return toPage(response, page)
  } catch (error) {
    throw new Error(error.message || 'Error obteniendo asistentes')
  }
}

// -------- CREATE / EDIT --------
export async function createEventRequest(payload) {
  try {
    return await apiClient.post('/api/events', payload)
  } catch (error) {
    throw apiError(error, 'Error creando la quedada')
  }
}

export async function updateEventRequest(eventId, payload) {
  try {
    return await apiClient.patch(`/api/events/${encodeURIComponent(eventId)}`, payload)
  } catch (error) {
    throw apiError(error, 'Error guardando la quedada')
  }
}

// -------- CHAT (T21) --------
// { conversationId, canWrite, readOnlyReason } for someone who is going (readOnlyReason: null | CANCELLED | ARCHIVED);
// 404 for anyone else, the waitlist included
export async function getEventChatRequest(eventId) {
  try {
    return await apiClient.get(`/api/events/${encodeURIComponent(eventId)}/chat`)
  } catch (error) {
    throw new Error(error.message || 'Error abriendo el chat de la quedada')
  }
}

// -------- CALENDAR (T21) --------
// The iCalendar file as text. It needs the token, so it is fetched (not a plain link) and saved as a file.
export async function getEventCalendarRequest(eventId) {
  try {
    return await apiClient.get(`/api/events/${encodeURIComponent(eventId)}.ics`, { headers: { Accept: 'text/calendar' } })
  } catch (error) {
    throw new Error(error.message || 'Error descargando el calendario')
  }
}

// -------- COMMUNITY EVENTS --------
// Upcoming events of a community the user can see
export async function getCommunityEventsRequest(slug, { page = 0, size = 5 } = {}) {
  try {
    const params = new URLSearchParams({ page: String(page), size: String(size) })
    const response = await apiClient.get(`/api/communities/${encodeURIComponent(slug)}/events?${params}`)
    return toPage(response, page)
  } catch (error) {
    throw new Error(error.message || 'Error obteniendo las quedadas de la comunidad')
  }
}

// T65b: events of a community that are already over, the most recent first (its wall)
export async function getCommunityPastEventsRequest(slug, { page = 0, size = 10 } = {}) {
  try {
    const params = new URLSearchParams({ page: String(page), size: String(size) })
    const response = await apiClient.get(`/api/communities/${encodeURIComponent(slug)}/events/past?${params}`)
    return toPage(response, page)
  } catch (error) {
    throw new Error(error.message || 'Error obteniendo las quedadas de la comunidad')
  }
}
