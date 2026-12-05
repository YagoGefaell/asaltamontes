// T64a: the event form in three steps (UX-6, Q-2 to Q-4), the pace suggested by level (D-068), the live preview and the
// values a new event starts with (her last event, her only community).
import { browserTimeZone, isoToZonedLocal, zonedLocalToIso } from './eventForm.js'

export const STEPS = [
  { key: 'what', label: 'Qué y cuándo', next: 'Siguiente: dónde' },
  { key: 'where', label: 'Dónde', next: 'Siguiente: cómo' },
  { key: 'how', label: 'Cómo' },
]

// Step of each field error (validateEventForm, the API's 400) and of each missing code (missingToPublish)
const FIELD_STEP = {
  title: 0, communityId: 0, type: 0, startsAt: 0, endsAt: 0, durationMin: 0,
  meetingPoint: 1, meetingPointName: 1, city: 1, location: 1,
  distanceKm: 2, level: 2, terrain: 2, pace: 2, capacity: 2, elevationGainM: 2, routeUrl: 2, externalUrl: 2,
  description: 2, timezone: 2,
}

export const stepOf = (field) => FIELD_STEP[field] ?? 0

/** The first step, in form order, with one of these fields; null if none. */
export function firstStepWith(fields) {
  const steps = fields.map(stepOf)
  return steps.length ? Math.min(...steps) : null
}

// ---------- date and time in two fields ----------

/** "2026-12-08T19:30" -> ['2026-12-08', '19:30']; a half-typed value keeps the half it has. */
export function splitLocal(local) {
  const [date = '', time = ''] = (local || '').split('T')
  return [date, time]
}

export const joinLocal = (date, time) => (date || time ? `${date}T${time}` : '')

// ---------- pace (D-068) ----------

// Seconds per km. One range per level; «Todos los niveles» or no level yet shows the three
const PACE_BY_LEVEL = {
  BEGINNER: [420, 480],
  INTERMEDIATE: [360, 420],
  ADVANCED: [300, 360],
}

/** The pace chips for a level: [[min, max], …]. */
export function suggestedPaces(level) {
  return PACE_BY_LEVEL[level] ? [PACE_BY_LEVEL[level]] : Object.values(PACE_BY_LEVEL)
}

// ---------- live preview (UX-6) ----------

const toNumber = (text) => {
  const value = String(text ?? '').trim()
  if (!value) return null
  const n = Number(value.replace(',', '.'))
  return Number.isFinite(n) ? n : null
}

/**
 * The event as the card will show it once published, from the values of the form. `base` is what the form does not
 * have: the event being edited, or (creating) herself as organizer and first one going. `community` is the one chosen.
 */
export function previewEvent(values, { base = {}, community = null } = {}) {
  const timezone = values.timezone || browserTimeZone()
  const signed = Boolean(community && values.hostedByCommunity)
  return {
    attendeeCount: 1,
    ...base,
    id: base.id ?? 'preview',
    status: 'SCHEDULED',
    // As the others see it: «Irene va», not «Vas tú»
    myStatus: null,
    title: values.title.trim() || 'Tu quedada',
    startsAt: zonedLocalToIso(values.startsAt, timezone),
    timezone,
    inProgress: false,
    meetingPointName: values.meetingPointName.trim() || null,
    city: values.city.trim() || null,
    distanceKm: toNumber(values.distanceKm),
    elevationGainM: toNumber(values.elevationGainM),
    capacity: toNumber(values.capacity),
    level: values.level || null,
    terrain: values.terrain || null,
    paceMinSPerKm: toNumber(values.paceMinSPerKm),
    paceMaxSPerKm: toNumber(values.paceMaxSPerKm),
    noOneLeftBehind: Boolean(values.noOneLeftBehind),
    ...(community
      ? { communityName: community.name, communityVerified: Boolean(community.verified), hostedByCommunity: signed }
      : base.id ? {} : { communityName: null, hostedByCommunity: false }),
  }
}

// ---------- values a new event starts with ----------

const DAY_MS = 86400000
const weekday = (date) => new Date(`${date}T00:00:00Z`).getUTCDay()
const addDays = (date, days) => new Date(Date.parse(`${date}T00:00:00Z`) + days * DAY_MS).toISOString().slice(0, 10)

/**
 * The next time with the weekday and the clock time of `startsAt` (ISO) in `timeZone`, after `now`, as a wall time
 * ("2026-12-08T19:30"). Her usual slot: the last one was a Tuesday at 19:30, the next Tuesday at 19:30.
 */
export function nextSameSlot(startsAt, timeZone, now = new Date()) {
  const last = isoToZonedLocal(startsAt, timeZone)
  if (!last) return ''
  const [lastDate, time] = splitLocal(last)
  const today = splitLocal(isoToZonedLocal(now.toISOString(), timeZone))[0]
  let date = addDays(today, (weekday(lastDate) - weekday(today) + 7) % 7)
  const at = zonedLocalToIso(`${date}T${time}`, timeZone)
  if (!at || new Date(at) <= now) date = addDays(date, 7)
  return `${date}T${time}`
}

const isCaptain = (community) => community?.role === 'OWNER' || community?.role === 'MODERATOR'

/**
 * What a new event starts with (T64a): her community (the one of her last event, or her only one), the slot, the
 * duration, the point and the pace of her last event. Only the keys it has a value for.
 */
export function defaultValues({ lastEvent = null, communities = [], now = new Date() } = {}) {
  const defaults = {}
  const lastCommunity = lastEvent?.communityId != null
    ? communities.find((c) => String(c.id) === String(lastEvent.communityId))
    : null
  const community = lastEvent ? lastCommunity : communities.length === 1 ? communities[0] : null
  if (community) {
    defaults.communityId = String(community.id)
    // Signed as the community only where she is a captain (D-054); her last one decides when there is one
    defaults.hostedByCommunity = isCaptain(community) && (lastEvent ? Boolean(lastEvent.hostedByCommunity) : true)
  }
  if (!lastEvent) return defaults

  const timezone = lastEvent.timezone || browserTimeZone()
  const startsAt = nextSameSlot(lastEvent.startsAt, timezone, now)
  if (startsAt) {
    defaults.startsAt = startsAt
    defaults.timezone = timezone
  }
  if (lastEvent.durationMin != null) defaults.durationMin = String(lastEvent.durationMin)
  if (lastEvent.latitude != null && lastEvent.longitude != null) {
    defaults.latitude = lastEvent.latitude
    defaults.longitude = lastEvent.longitude
    defaults.meetingPointName = lastEvent.meetingPointName ?? ''
    defaults.city = lastEvent.city ?? ''
  }
  if (lastEvent.paceMinSPerKm != null) defaults.paceMinSPerKm = String(lastEvent.paceMinSPerKm)
  if (lastEvent.paceMaxSPerKm != null) defaults.paceMaxSPerKm = String(lastEvent.paceMaxSPerKm)
  return defaults
}

/** The last place she used, for the «Último: …» chip and to open the map there; null without one. */
export function lastPlaceOf(lastEvent) {
  if (lastEvent?.latitude == null || lastEvent?.longitude == null) return null
  return {
    meetingPointName: lastEvent.meetingPointName ?? '',
    city: lastEvent.city ?? '',
    latitude: lastEvent.latitude,
    longitude: lastEvent.longitude,
  }
}
