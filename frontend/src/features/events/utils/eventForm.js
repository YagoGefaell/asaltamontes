// Event form: initial values, validation mirroring the API (CreateEventDto / UpdateEventDto) and request payloads.
// Dates are typed as local wall time ("2026-11-02T09:30") and mean that time in the event's timezone.

export const TITLE_MAX = 120
export const DESCRIPTION_MAX = 4000
export const MEETING_POINT_MAX = 200
export const CITY_MAX = 80
export const LINK_MAX = 500
// T87 «Qué saber»
export const WHAT_TO_BRING_MAX = 300
export const STOP_NOTE_MAX = 120
export const REGROUP_POINT_MAX = 200

// Duration chips of the form (minutes); «Otra» opens a number field (T57a: durationMin, up to a week)
export const DURATION_CHOICES = [45, 60, 90, 120]
export const DURATION_MAX = 10080

// Pace choices, seconds per km: 3:00 to 12:00 every 15 s (T57a accepts 2:00-20:00)
export const PACE_CHOICES = Array.from({ length: 37 }, (_, i) => 180 + i * 15)

// Coordinates with ~1 m precision are plenty and keep the payload tidy
export const roundCoordinate = (n) => Math.round(n * 1e6) / 1e6

export const browserTimeZone = () => Intl.DateTimeFormat().resolvedOptions().timeZone

export const EMPTY_FORM = {
  title: '',
  description: '',
  type: 'MEETUP',
  startsAt: '',
  endsAt: '',
  // IANA zone of the event (D-019): the browser's by default, changeable under "Más opciones"
  timezone: browserTimeZone(),
  meetingPointName: '',
  latitude: null,
  longitude: null,
  city: '',
  distanceKm: '',
  elevationGainM: '',
  capacity: '',
  visibility: 'PUBLIC',
  // T95: chosen for this event with «Cambiar» (otherwise it follows the setting)
  visibilityCustom: false,
  communityId: '',
  // T57a/T57c
  durationMin: '',
  level: '',
  terrain: '',
  paceMinSPerKm: '',
  paceMaxSPerKm: '',
  noOneLeftBehind: false,
  routeUrl: '',
  externalUrl: '',
  hostedByCommunity: false,
  // T80: '' (once), 'WEEKLY' or 'BIWEEKLY'; only when creating it
  repeat: '',
  // T87 «Qué saber»: the photo shown (its URL) and, once she uploads one, its media id (what the API takes)
  meetingPointPhotoUrl: '',
  meetingPointPhotoMediaId: null,
  whatToBring: '',
  hasStop: false,
  stopNote: '',
  regroupPoint: '',
  // T84 (D-066.6): slugs of the chosen tags, at most EVENT_TAGS_MAX
  tags: [],
}

export const EVENT_TAGS_MAX = 3

// ---------- timezones ----------

// Offset (ms) of `timeZone` at the instant `ts`: wall clock minus UTC
function zoneOffset(ts, timeZone) {
  const parts = new Intl.DateTimeFormat('en-US', {
    timeZone, hourCycle: 'h23', year: 'numeric', month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit', second: '2-digit',
  }).formatToParts(new Date(ts))
  const get = (type) => Number(parts.find((p) => p.type === type).value)
  const wall = Date.UTC(get('year'), get('month') - 1, get('day'), get('hour'), get('minute'), get('second'))
  return wall - Math.floor(ts / 1000) * 1000
}

const LOCAL_RE = /^(\d{4})-(\d{2})-(\d{2})T(\d{2}):(\d{2})$/

/** "2026-11-02T09:30" as a wall time in `timeZone` -> ISO instant; null if the text or the zone are not valid. */
export function zonedLocalToIso(local, timeZone = browserTimeZone()) {
  const m = LOCAL_RE.exec(local || '')
  if (!m) return null
  const [y, mo, d, h, mi] = m.slice(1).map(Number)
  const naive = Date.UTC(y, mo - 1, d, h, mi)
  if (new Date(naive).getUTCDate() !== d) return null // 31 Feb and the like
  try {
    let ts = naive - zoneOffset(naive, timeZone)
    // Around a DST change the first guess can be off by the shift: recompute with the offset at the result
    ts = naive - zoneOffset(ts, timeZone)
    return new Date(ts).toISOString()
  } catch {
    return null
  }
}

/** ISO instant -> "2026-11-02T09:30" wall time in `timeZone` (for datetime-local inputs). */
export function isoToZonedLocal(iso, timeZone = browserTimeZone()) {
  if (!iso) return ''
  const ts = new Date(iso).getTime()
  if (Number.isNaN(ts)) return ''
  let offset
  try {
    offset = zoneOffset(ts, timeZone)
  } catch {
    offset = zoneOffset(ts, browserTimeZone())
  }
  return new Date(ts + offset).toISOString().slice(0, 16)
}

// ---------- values <-> event ----------

/** Form values from an existing event (edit mode), with the dates in the event's own timezone. */
export function formFromEvent(event) {
  const zone = event.timezone || browserTimeZone()
  return {
    title: event.title ?? '',
    description: event.description ?? '',
    type: event.type ?? 'MEETUP',
    startsAt: isoToZonedLocal(event.startsAt, zone),
    endsAt: isoToZonedLocal(event.endsAt, zone),
    timezone: zone,
    meetingPointName: event.meetingPointName ?? '',
    latitude: event.latitude ?? null,
    longitude: event.longitude ?? null,
    city: event.city ?? '',
    distanceKm: event.distanceKm != null ? String(event.distanceKm) : '',
    elevationGainM: event.elevationGainM != null ? String(event.elevationGainM) : '',
    capacity: event.capacity != null ? String(event.capacity) : '',
    visibility: event.visibility ?? 'PUBLIC',
    visibilityCustom: Boolean(event.customVisibility),
    communityId: event.communityId != null ? String(event.communityId) : '',
    durationMin: event.durationMin != null ? String(event.durationMin) : '',
    level: event.level ?? '',
    terrain: event.terrain ?? '',
    paceMinSPerKm: event.paceMinSPerKm != null ? String(event.paceMinSPerKm) : '',
    paceMaxSPerKm: event.paceMaxSPerKm != null ? String(event.paceMaxSPerKm) : '',
    noOneLeftBehind: Boolean(event.noOneLeftBehind),
    routeUrl: event.routeUrl ?? '',
    externalUrl: event.externalUrl ?? '',
    hostedByCommunity: Boolean(event.hostedByCommunity),
    meetingPointPhotoUrl: event.meetingPointPhotoUrl ?? '',
    meetingPointPhotoMediaId: null,
    whatToBring: event.whatToBring ?? '',
    hasStop: Boolean(event.hasStop),
    stopNote: event.stopNote ?? '',
    regroupPoint: event.regroupPoint ?? '',
    tags: (event.tags ?? []).map((tag) => tag.slug),
  }
}

// ---------- validation ----------

const toNumber = (text) => (String(text).trim() === '' ? null : Number(String(text).replace(',', '.')))

/**
 * Field errors (empty object = valid). `timeZone` is the event's; `original` is set when editing:
 * the API only demands a future start when the start changes.
 */
export function validateEventForm(values, { timeZone = values.timezone || browserTimeZone(), now = new Date(), original = null } = {}) {
  const errors = {}
  const title = values.title.trim()
  if (!title) errors.title = 'El título es obligatorio'
  else if (title.length > TITLE_MAX) errors.title = `El título no puede superar los ${TITLE_MAX} caracteres`

  if (values.description.length > DESCRIPTION_MAX) errors.description = `La descripción no puede superar los ${DESCRIPTION_MAX} caracteres`
  if (!values.type) errors.type = 'El tipo de evento es obligatorio'

  const startsIso = zonedLocalToIso(values.startsAt, timeZone)
  // T64a: day and time are two fields, so one of them can be missing ("2026-12-08T" / "T19:30")
  const [startDate, startTime] = (values.startsAt || '').split('T')
  if (!startDate) errors.startsAt = 'La fecha de inicio es obligatoria'
  else if (!startTime) errors.startsAt = 'Falta la hora'
  else if (!startsIso) errors.startsAt = 'Fecha de inicio no válida'
  else if (new Date(startsIso) <= now && (!original || values.startsAt !== original.startsAt || values.timezone !== original.timezone)) {
    errors.startsAt = 'El evento tiene que empezar en el futuro'
  }

  if (values.endsAt) {
    const endsIso = zonedLocalToIso(values.endsAt, timeZone)
    if (!endsIso) errors.endsAt = 'Fecha de fin no válida'
    else if (startsIso && new Date(endsIso) <= new Date(startsIso)) errors.endsAt = 'El evento tiene que terminar después de empezar'
  }

  if (values.meetingPointName.length > MEETING_POINT_MAX) errors.meetingPointName = `El punto de encuentro no puede superar los ${MEETING_POINT_MAX} caracteres`
  if (values.city.length > CITY_MAX) errors.city = `La ciudad no puede superar los ${CITY_MAX} caracteres`

  // The point is set through the map, so both or none always hold; the check mirrors the API anyway
  if ((values.latitude == null) !== (values.longitude == null)) errors.location = 'Indica latitud y longitud, o ninguna de las dos'
  else if (values.latitude != null && (values.latitude < -90 || values.latitude > 90 || values.longitude < -180 || values.longitude > 180)) {
    errors.location = 'Ubicación no válida'
  }

  const distance = toNumber(values.distanceKm)
  if (distance != null && (Number.isNaN(distance) || distance < 0.1)) errors.distanceKm = 'La distancia debe ser positiva'
  else if (distance != null && distance > 9999.9) errors.distanceKm = 'Distancia no válida'

  const elevation = toNumber(values.elevationGainM)
  if (elevation != null && (!Number.isInteger(elevation) || elevation < 0)) errors.elevationGainM = 'El desnivel no puede ser negativo'
  else if (elevation != null && elevation > 20000) errors.elevationGainM = 'Desnivel no válido'

  const capacity = toNumber(values.capacity)
  if (capacity != null && (!Number.isInteger(capacity) || capacity < 1)) errors.capacity = 'Debe haber al menos una plaza'
  else if (capacity != null && capacity > 500) errors.capacity = 'Como máximo 500 plazas'

  if (values.visibility === 'COMMUNITY' && !values.communityId) errors.communityId = 'Un evento solo para miembros necesita una comunidad'

  const duration = toNumber(values.durationMin)
  if (duration != null && (!Number.isInteger(duration) || duration < 1)) errors.durationMin = 'La duración debe ser de al menos un minuto'
  else if (duration != null && duration > DURATION_MAX) errors.durationMin = 'Como máximo una semana'

  const paceMin = toNumber(values.paceMinSPerKm)
  const paceMax = toNumber(values.paceMaxSPerKm)
  if (paceMin != null && paceMax != null && paceMin > paceMax) errors.pace = 'El ritmo más rápido no puede ser mayor que el más lento'

  for (const [name, max, message] of [
    ['whatToBring', WHAT_TO_BRING_MAX, '«Qué llevar»'],
    ['stopNote', STOP_NOTE_MAX, 'La parada'],
    ['regroupPoint', REGROUP_POINT_MAX, 'El punto de reagrupamiento'],
  ]) {
    if ((values[name] ?? '').length > max) errors[name] = `${message} no puede superar los ${max} caracteres`
  }

  for (const [name, label] of [['routeUrl', 'de la ruta'], ['externalUrl', 'de inscripción']]) {
    const link = values[name].trim()
    if (!link) continue
    if (link.length > LINK_MAX) errors[name] = `El enlace ${label} no puede superar los ${LINK_MAX} caracteres`
    else if (!/^https:\/\/[^\s]+$/.test(link)) errors[name] = `El enlace ${label} debe empezar por https://`
  }
  return errors
}

// «Por definir» is not a place (brief §5), with any case and accents; the API rejects it as well (T57b)
const isUndefinedPlace = (name) => {
  const plain = name.trim().toLowerCase().normalize('NFD').replace(/\p{M}/gu, '')
  return plain === '' || plain === 'por definir'
}

/**
 * What is still missing to publish (Q-4), in the order of the form, as the API's codes (T57b) with the words the button
 * uses: { meetingPoint: 'punto en el mapa', … }. Empty object = it can be published.
 */
export function missingToPublish(values) {
  const missing = {}
  if (values.latitude == null || values.longitude == null) missing.meetingPoint = 'punto en el mapa'
  if (isUndefinedPlace(values.meetingPointName)) missing.meetingPointName = 'nombre del punto de encuentro'
  if (toNumber(values.distanceKm) == null) missing.distanceKm = 'distancia'
  if (!values.level) missing.level = 'nivel'
  if (!values.terrain) missing.terrain = 'terreno'
  return missing
}

// ---------- payloads ----------

const orNull = (text) => ((text ?? '').trim() === '' ? null : text.trim())

/** Body of POST /api/events. Empty optional fields are left out. */
export function toCreatePayload(values, timeZone = values.timezone || browserTimeZone()) {
  const payload = {
    title: values.title.trim(),
    type: values.type,
    startsAt: zonedLocalToIso(values.startsAt, timeZone),
    timezone: timeZone,
  }
  const optional = {
    description: orNull(values.description),
    // Without a duration, the end an old event had (T57a derives it from durationMin otherwise)
    endsAt: !values.durationMin && values.endsAt ? zonedLocalToIso(values.endsAt, timeZone) : null,
    meetingPointName: orNull(values.meetingPointName),
    latitude: values.latitude,
    longitude: values.longitude,
    city: orNull(values.city),
    distanceKm: toNumber(values.distanceKm),
    elevationGainM: toNumber(values.elevationGainM),
    capacity: toNumber(values.capacity),
    communityId: values.communityId || null,
    durationMin: toNumber(values.durationMin),
    level: values.level || null,
    terrain: values.terrain || null,
    paceMinSPerKm: toNumber(values.paceMinSPerKm),
    paceMaxSPerKm: toNumber(values.paceMaxSPerKm),
    routeUrl: orNull(values.routeUrl),
    // Only races carry a registration link
    externalUrl: values.type === 'RACE' ? orNull(values.externalUrl) : null,
    // T87 «Qué saber»: a new photo goes as its media id (see toUpdatePayload for taking it away)
    meetingPointPhotoMediaId: values.meetingPointPhotoMediaId || null,
    whatToBring: orNull(values.whatToBring),
    regroupPoint: orNull(values.regroupPoint),
    stopNote: values.hasStop ? orNull(values.stopNote) : null,
    tags: values.tags?.length ? [...values.tags] : null,
  }
  for (const [key, value] of Object.entries(optional)) if (value != null) payload[key] = value
  payload.noOneLeftBehind = Boolean(values.noOneLeftBehind)
  payload.hasStop = Boolean(values.hasStop)
  if (values.communityId && values.hostedByCommunity) payload.hostedByCommunity = true
  // T80 (D-065): same weekday and time, every week or every other week
  if (values.repeat) payload.repeat = { frequency: values.repeat }
  // T95 (D-076): chosen for this event, kept when the setting changes; otherwise the server takes the setting
  if (values.visibilityCustom) {
    payload.visibility = values.visibility
    payload.customVisibility = true
  }
  return payload
}

// The community and who signs it are chosen once, when creating it. Who sees it is not sent: it is the setting of the
// community or of the organizer (T94, D-075)
const KEPT_OUT_OF_PATCH = ['communityId', 'hostedByCommunity', 'customVisibility', 'repeat']

/**
 * Body of PATCH /api/events/{id}: only what changed. A field she emptied goes out as an explicit null, which the
 * API reads as "clear it" (D-020); a field that did not change is left out.
 * The wall times are read in each side's own zone, so changing only the zone moves the instants (same clock time,
 * another place).
 */
export function toUpdatePayload(values, original, timeZone = values.timezone || browserTimeZone()) {
  const full = toCreatePayload(values, timeZone)
  const before = toCreatePayload(original, original.timezone || timeZone)
  const payload = {}
  for (const key of new Set([...Object.keys(full), ...Object.keys(before)])) {
    if (KEPT_OUT_OF_PATCH.includes(key)) continue
    // T84: the list replaces the old one whole; an empty one takes them all away
    if (key === 'tags') {
      if (String(full.tags ?? []) !== String(before.tags ?? [])) payload.tags = full.tags ?? []
      continue
    }
    if (full[key] !== before[key]) payload[key] = full[key] ?? null
  }
  // T87: the photo it had comes as a URL, not an id; taking it away is an explicit null
  if (original.meetingPointPhotoUrl && !values.meetingPointPhotoUrl && !values.meetingPointPhotoMediaId) {
    payload.meetingPointPhotoMediaId = null
  }
  return payload
}

