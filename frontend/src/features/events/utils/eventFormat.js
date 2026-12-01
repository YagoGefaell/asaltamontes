// Types of the brief (Q-7, T57a), each with the line that explains it in the form
export const EVENT_TYPES = {
  MEETUP: 'Salida abierta',
  TRAINING: 'Entreno de comunidad',
  RACE: 'Carrera',
  EVENT: 'Evento',
}

export const EVENT_TYPE_HINTS = {
  MEETUP: 'Cualquiera puede apuntarse',
  TRAINING: 'El entreno de tu grupo, abierto a quien quiera probar',
  RACE: 'Vamos juntas a una carrera: con enlace de inscripción',
  EVENT: 'Charla, viaje, foto de grupo… algo que no es correr',
}

// D-052.2: who the event is for. Required to publish
export const EVENT_LEVELS = {
  BEGINNER: 'Principiante',
  INTERMEDIATE: 'Medio',
  ADVANCED: 'Avanzado',
  ALL: 'Todos los niveles',
}

export const EVENT_TERRAINS = {
  ROAD: 'Asfalto',
  TRACK: 'Pista',
  TRAIL: 'Trail',
  MIXED: 'Mixto',
}

/** Seconds per km -> "6:30". */
export function formatPace(seconds) {
  if (seconds == null) return ''
  return `${Math.floor(seconds / 60)}:${String(seconds % 60).padStart(2, '0')}`
}

const browserZone = () => Intl.DateTimeFormat().resolvedOptions().timeZone

// Dates and numbers follow the locale of the browser (no Spain assumptions, D-019); `locale` is for tests
const browserLocale = () => (typeof navigator !== 'undefined' && navigator.languages?.[0]) || undefined

function formatIn(date, timeZone, options, locale = browserLocale()) {
  const opts = { ...options }
  if (timeZone) opts.timeZone = timeZone
  try {
    return new Intl.DateTimeFormat(locale, opts).format(date)
  } catch {
    // Unknown timezone id: fall back to the browser's
    return new Intl.DateTimeFormat(locale, options).format(date)
  }
}

/** Day and month for the big date badge of the card: { day: '25', month: 'oct' } */
export function formatDateBadge(iso, timeZone, locale) {
  const date = new Date(iso)
  return {
    day: formatIn(date, timeZone, { day: 'numeric' }, locale),
    month: formatIn(date, timeZone, { month: 'short' }, locale).replace('.', ''),
  }
}

/** "sábado, 25 de octubre · 09:30" at the event's place; adds the zone when it differs from the viewer's. */
export function formatEventDateTime(iso, timeZone, locale, viewerZone = browserZone()) {
  const date = new Date(iso)
  const day = formatIn(date, timeZone, { weekday: 'long', day: 'numeric', month: 'long' }, locale)
  const time = formatIn(date, timeZone, { hour: '2-digit', minute: '2-digit' }, locale)
  let text = `${day} · ${time}`
  if (timeZone && timeZone !== viewerZone) {
    text += ` (${timeZone.replace(/_/g, ' ')})`
  }
  return text
}

/** The same moment in the viewer's own zone, or '' when it is the event's zone (nothing to add). */
export function formatViewerDateTime(iso, timeZone, locale, viewerZone = browserZone()) {
  if (!timeZone || timeZone === viewerZone) return ''
  const date = new Date(iso)
  const day = formatIn(date, viewerZone, { weekday: 'short', day: 'numeric', month: 'short' }, locale)
  const time = formatIn(date, viewerZone, { hour: '2-digit', minute: '2-digit' }, locale)
  return `${day} · ${time}`
}

// Distances are stored in SI (km, m) and only formatted here, with the viewer's number format
export function formatDistance(distanceKm, elevationGainM, locale = browserLocale()) {
  const parts = []
  if (distanceKm != null) parts.push(`${Number(distanceKm).toLocaleString(locale, { maximumFractionDigits: 1 })} km`)
  if (elevationGainM != null) parts.push(`${Number(elevationGainM).toLocaleString(locale)} m+`)
  return parts.join(' · ')
}

export function formatPlaces(attendeeCount, capacity) {
  return capacity == null ? `${attendeeCount} apuntadas` : `${attendeeCount}/${capacity}`
}

export function isFull(event) {
  return event.capacity != null && event.attendeeCount >= event.capacity
}

/**
 * T56a: started (in progress or over). The server refuses joining from the start (EventService.requireOpen), so the
 * app no longer offers it. `inProgress` comes from the server; `startsAt` covers a list loaded before the start.
 */
export function hasStarted(event, now = Date.now()) {
  if (event.status === 'FINISHED' || event.inProgress) return true
  const start = event.startsAt ? Date.parse(event.startsAt) : NaN
  return Number.isFinite(start) && start <= now
}

/**
 * T56b: hers, so the calendar and the map highlight it: she organizes it, goes or waits for a place. `myStatus` comes from
 * the listing (null when she is not in).
 */
export function isMine(event, username) {
  if (!event) return false
  if (username && event.organizerUsername === username) return true
  return event.myStatus === 'GOING' || event.myStatus === 'WAITLIST'
}

/** Directions link: opens Google Maps, or the native maps app on phones. */
export function directionsUrl(latitude, longitude) {
  return `https://www.google.com/maps/dir/?api=1&destination=${latitude},${longitude}`
}

/** "10:00" at the event's place. */
export function formatTime(iso, timeZone, locale) {
  return formatIn(new Date(iso), timeZone, { hour: '2-digit', minute: '2-digit' }, locale)
}
