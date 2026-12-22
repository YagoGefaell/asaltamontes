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

/** Pace chip: «6:30–7:00 min/km», or one end when only one is set; '' without pace. */
export function formatPaceRange(min, max) {
  if (min == null && max == null) return ''
  if (min == null || max == null || min === max) return `${formatPace(min ?? max)} min/km`
  return `${formatPace(min)}–${formatPace(max)} min/km`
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

/** Calendar parts of a moment at a zone, for comparing days: { y, m, d, wd } (wd: 0 = Monday). */
function partsIn(date, timeZone) {
  let parts
  try {
    parts = new Intl.DateTimeFormat('en-US', { timeZone, year: 'numeric', month: 'numeric', day: 'numeric', weekday: 'short' }).formatToParts(date)
  } catch {
    parts = new Intl.DateTimeFormat('en-US', { year: 'numeric', month: 'numeric', day: 'numeric', weekday: 'short' }).formatToParts(date)
  }
  const get = (type) => parts.find((p) => p.type === type)?.value
  return {
    y: Number(get('year')),
    m: Number(get('month')),
    d: Number(get('day')),
    wd: ['Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun'].indexOf(get('weekday')),
  }
}

/** Whole calendar days from `now` to `date`, both counted at the event's zone (0 = today, 1 = tomorrow). */
function daysBetween(now, date, timeZone) {
  const a = partsIn(now, timeZone)
  const b = partsIn(date, timeZone)
  return Math.round((Date.UTC(b.y, b.m - 1, b.d) - Date.UTC(a.y, a.m - 1, a.d)) / 86400000)
}

/** The year at the event's zone when it is not this year (A-1, BUG-149), or null. */
function otherYear(date, timeZone, now) {
  const year = partsIn(date, timeZone).y
  return year !== partsIn(now, timeZone).y ? String(year) : null
}

const capitalize = (text) => (text ? text.charAt(0).toUpperCase() + text.slice(1) : text)

/**
 * The date block of the card, like a calendar page (D-053): { month: 'dic', day: '2', weekday: 'mar', year: null }.
 * `year` only when it is not this year (A-1, BUG-149).
 */
export function formatDateBadge(iso, timeZone, locale, now = Date.now()) {
  const date = new Date(iso)
  return {
    day: formatIn(date, timeZone, { day: 'numeric' }, locale),
    month: formatIn(date, timeZone, { month: 'short' }, locale).replace('.', ''),
    weekday: formatIn(date, timeZone, { weekday: 'short' }, locale).replace('.', ''),
    year: otherYear(date, timeZone, new Date(now)),
  }
}

/**
 * When, in natural language (UX-3), at the event's zone: «Hoy 19:30», «Mañana 9:30», «Este domingo 9:00» (later this
 * week), «En 5 días · 8:00» (within a week, next week) and after that the short date, «Domingo 7 mar 2027 · 10:00»,
 * with the year only when it is not this year (A-1).
 */
export function formatWhen(iso, timeZone, locale, now = Date.now()) {
  const date = new Date(iso)
  const today = new Date(now)
  const time = formatIn(date, timeZone, { hour: 'numeric', minute: '2-digit' }, locale)
  const days = daysBetween(today, date, timeZone)
  if (days === 0) return `Hoy ${time}`
  if (days === 1) return `Mañana ${time}`
  if (days > 1 && days < 7) {
    const sameWeek = partsIn(today, timeZone).wd + days <= 6
    if (sameWeek) return `Este ${formatIn(date, timeZone, { weekday: 'long' }, locale)} ${time}`
    return `En ${days} días · ${time}`
  }
  // Short so the time still fits in the card's line: «Domingo 7 mar 2027 · 10:00»
  const parts = [
    capitalize(formatIn(date, timeZone, { weekday: 'long' }, locale)),
    formatIn(date, timeZone, { day: 'numeric' }, locale),
    formatIn(date, timeZone, { month: 'short' }, locale).replace('.', ''),
  ]
  const year = otherYear(date, timeZone, today)
  if (year) parts.push(year)
  return `${parts.join(' ')} · ${time}`
}

/**
 * T124: the detail's orange line, only when it adds to the full date below: «Hoy», «Mañana», «Este domingo», «En 5 días».
 * Null for a past event or one a week or more ahead.
 */
export function formatSoon(iso, timeZone, locale, now = Date.now()) {
  const days = daysBetween(new Date(now), new Date(iso), timeZone)
  return days >= 0 && days < 7 ? formatWhen(iso, timeZone, locale, now) : null
}

/** T124 (Q-6): the type in the detail; a training no community organizes is just «Entreno». */
export function eventTypeLabel(event) {
  if (event.type === 'TRAINING' && !event.hostedByCommunity) return 'Entreno'
  return EVENT_TYPES[event.type] ?? event.type
}

/** "sábado, 25 de octubre · 09:30" at the event's place (with the year when it is not this year); adds the zone when it differs from the viewer's. */
export function formatEventDateTime(iso, timeZone, locale, viewerZone = browserZone(), now = Date.now()) {
  const date = new Date(iso)
  const options = { weekday: 'long', day: 'numeric', month: 'long' }
  // A-1, BUG-149: the year when it is not this year
  if (otherYear(date, timeZone, new Date(now))) options.year = 'numeric'
  const day = formatIn(date, timeZone, options, locale)
  const time = formatIn(date, timeZone, { hour: '2-digit', minute: '2-digit' }, locale)
  let text = `${day} · ${time}`
  if (timeZone && timeZone !== viewerZone) {
    text += ` (${timeZone.replace(/_/g, ' ')})`
  }
  return text
}

/** The same moment in the viewer's own zone, or '' when it is the event's zone (nothing to add). */
export function formatViewerDateTime(iso, timeZone, locale, viewerZone = browserZone(), now = Date.now()) {
  if (!timeZone || timeZone === viewerZone) return ''
  const date = new Date(iso)
  const options = { weekday: 'short', day: 'numeric', month: 'short' }
  if (otherYear(date, viewerZone, new Date(now))) options.year = 'numeric'
  const day = formatIn(date, viewerZone, options, locale)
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

/**
 * The link to share an event (T60a): a public, published event shares the public link (its preview shows the event, it
 * opens without an account); any other keeps the link of the app, which asks for a session and checks who can see it.
 */
export function shareUrl(event, origin = window.location.origin) {
  const shareable = event.visibility === 'PUBLIC' && !['DRAFT', 'CANCELLED', 'FINISHED'].includes(event.status)
  return `${origin}/${shareable ? 'q' : 'events'}/${event.id}`
}

/** «Compartir por WhatsApp» (UX-8): wa.me opens the app on the phone, or WhatsApp Web, with the title and the link. */
export function whatsappUrl(event, origin) {
  return `https://wa.me/?text=${encodeURIComponent(`${event.title} ${shareUrl(event, origin)}`)}`
}

/** "10:00" at the event's place. */
export function formatTime(iso, timeZone, locale) {
  return formatIn(new Date(iso), timeZone, { hour: '2-digit', minute: '2-digit' }, locale)
}

/**
 * The confirmation that «Voy» turns into (UX-12, T62b): «¡Te esperamos hoy!», «… mañana!», «… el domingo!» within a
 * week, «… el 7 de marzo!» after that. At the event's zone.
 */
export function cheerFor(iso, timeZone, locale, now = Date.now()) {
  const date = new Date(iso)
  const days = daysBetween(new Date(now), date, timeZone)
  if (days <= 0) return '¡Te esperamos hoy!'
  if (days === 1) return '¡Te esperamos mañana!'
  if (days < 7) return `¡Te esperamos el ${formatIn(date, timeZone, { weekday: 'long' }, locale)}!`
  return `¡Te esperamos el ${formatIn(date, timeZone, { day: 'numeric', month: 'long' }, locale)}!`
}

/** Estimated duration for the detail (T62b): «unos 50 min», «una hora», «unas 2 h», «1 h 30». */
export function formatDuration(minutes) {
  if (!Number.isFinite(minutes) || minutes <= 0) return null
  if (minutes < 60) return `unos ${minutes} min`
  const hours = Math.floor(minutes / 60)
  const rest = minutes % 60
  if (rest === 0) return hours === 1 ? 'una hora' : `unas ${hours} h`
  return `${hours} h ${String(rest).padStart(2, '0')}`
}

// T80: the day of a series (java.time.DayOfWeek), once a week and every other week
const SERIES_DAYS = {
  MONDAY: ['lunes', 'lunes'], TUESDAY: ['martes', 'martes'], WEDNESDAY: ['miércoles', 'miércoles'],
  THURSDAY: ['jueves', 'jueves'], FRIDAY: ['viernes', 'viernes'], SATURDAY: ['sábado', 'sábados'], SUNDAY: ['domingo', 'domingos'],
}

/** «Se repite cada martes» / «Se repite cada dos sábados» (T80); null when it does not repeat (any more). */
export function formatRepeat(series) {
  if (!series?.active) return null
  const day = SERIES_DAYS[series.dayOfWeek]
  if (!day) return 'Se repite'
  return series.frequency === 'BIWEEKLY' ? `Se repite cada dos ${day[1]}` : `Se repite cada ${day[0]}`
}
