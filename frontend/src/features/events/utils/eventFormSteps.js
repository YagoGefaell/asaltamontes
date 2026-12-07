// T64a: the event form in three steps (UX-6, Q-2 to Q-4), the pace suggested by level (D-068) and the values a new
// event starts with (her last event, her only community). T64b: the values of a copy («Repetir la última», «Duplicar»).
import { DURATION_MAX, browserTimeZone, formFromEvent, isoToZonedLocal, zonedLocalToIso } from './eventForm.js'

export const STEPS = [
  { key: 'what', label: 'Qué' },
  { key: 'where', label: 'Cuándo y dónde' },
  { key: 'how', label: 'Cómo' },
]

// Step of each field error (validateEventForm, the API's 400) and of each missing code (missingToPublish)
const FIELD_STEP = {
  title: 0, communityId: 0, type: 0,
  startsAt: 1, endsAt: 1, durationMin: 1, meetingPoint: 1, meetingPointName: 1, city: 1, location: 1,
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

// ---------- copies (T64b) ----------

/**
 * The form of a new event copied from `event`: everything but the date and the status. `repeat` («Repetir la última»)
 * proposes the same slot the next time it comes after now and after it; a duplicate keeps only the clock time, so the day is still to choose.
 * The community stays if she can still organize in it (`communities`), and it is signed as the community only where
 * she is a captain (D-054).
 */
export function copyValues(event, { communities = [], repeat = false, now = new Date() } = {}) {
  const values = formFromEvent(event)
  const timezone = values.timezone
  // After the copied one too: repeating her next event proposes the week after it, not the same day
  const after = new Date(Math.max(now.getTime(), Date.parse(event.startsAt) || 0))
  values.startsAt = repeat
    ? nextSameSlot(event.startsAt, timezone, after)
    : joinLocal('', splitLocal(values.startsAt)[1])
  values.endsAt = ''
  // An old event without a duration had an end: its length carries over as the duration
  if (!values.durationMin && event.startsAt && event.endsAt) {
    const minutes = Math.round((Date.parse(event.endsAt) - Date.parse(event.startsAt)) / 60000)
    if (minutes >= 1 && minutes <= DURATION_MAX) values.durationMin = String(minutes)
  }
  const community = communities.find((c) => String(c.id) === values.communityId)
  if (!community) {
    values.communityId = ''
    values.hostedByCommunity = false
    // «Solo miembros» needs the community it no longer has: back to the setting
    if (values.visibility === 'COMMUNITY') values.visibilityCustom = false
  } else if (!isCaptain(community)) {
    values.hostedByCommunity = false
  }
  return values
}
