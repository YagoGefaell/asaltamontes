import { describe, expect, it } from 'vitest'
import { EMPTY_FORM } from './eventForm.js'
import {
  copyValues, defaultValues, firstStepWith, joinLocal, lastPlaceOf, nextSameSlot, splitLocal, stepOf, suggestedPaces,
} from './eventFormSteps.js'

const MADRID = 'Europe/Madrid'
// Friday 4 Dec 2026, 12:00 in Madrid
const NOW = new Date('2026-12-04T11:00:00Z')

describe('steps (T64a)', () => {
  it('puts each field and each missing code in its step', () => {
    expect(['title', 'type', 'communityId'].map(stepOf)).toEqual([0, 0, 0])
    expect(['startsAt', 'durationMin', 'meetingPoint', 'meetingPointName', 'location', 'city'].map(stepOf)).toEqual([1, 1, 1, 1, 1, 1])
    expect(['distanceKm', 'level', 'terrain', 'pace', 'capacity', 'routeUrl', 'timezone'].map(stepOf)).toEqual([2, 2, 2, 2, 2, 2, 2])
  })

  it('finds the first step with something to fix', () => {
    expect(firstStepWith(['terrain', 'meetingPoint'])).toBe(1)
    expect(firstStepWith(['routeUrl', 'title'])).toBe(0)
    expect(firstStepWith([])).toBeNull()
  })

  it('splits and joins the day and the time, also half typed', () => {
    expect(splitLocal('2026-12-08T19:30')).toEqual(['2026-12-08', '19:30'])
    expect(splitLocal('')).toEqual(['', ''])
    expect(joinLocal('2026-12-08', '')).toBe('2026-12-08T')
    expect(joinLocal('', '19:30')).toBe('T19:30')
    expect(joinLocal('', '')).toBe('')
  })
})

describe('pace by level (D-068)', () => {
  it('suggests the range of the level, or the three when every level fits', () => {
    expect(suggestedPaces('BEGINNER')).toEqual([[420, 480]])
    expect(suggestedPaces('ADVANCED')).toEqual([[300, 360]])
    expect(suggestedPaces('ALL')).toHaveLength(3)
    expect(suggestedPaces('')).toHaveLength(3)
  })
})

describe('nextSameSlot', () => {
  it('proposes the same weekday and time, the next time it comes', () => {
    // Tuesday 1 Dec at 19:30 in Madrid -> Tuesday 8 Dec at 19:30
    expect(nextSameSlot('2026-12-01T18:30:00Z', MADRID, NOW)).toBe('2026-12-08T19:30')
  })

  it('today if the time is still to come, next week if it has passed', () => {
    expect(nextSameSlot('2026-11-27T18:30:00Z', MADRID, NOW)).toBe('2026-12-04T19:30')
    expect(nextSameSlot('2026-11-27T08:00:00Z', MADRID, NOW)).toBe('2026-12-11T09:00')
  })

  it('reads the slot in the zone of the event', () => {
    // 01:00 UTC on a Wednesday is 20:00 on Tuesday in Lima
    expect(nextSameSlot('2026-12-02T01:00:00Z', 'America/Lima', NOW)).toBe('2026-12-08T20:00')
  })
})

describe('defaultValues', () => {
  const vigo = { id: 'c1', name: 'Asaltamontes Vigo', role: 'OWNER' }
  const lugo = { id: 'c2', name: 'Trail Lugo', role: 'MEMBER' }
  const last = {
    communityId: 'c1', hostedByCommunity: true, startsAt: '2026-12-01T18:30:00Z', timezone: MADRID, durationMin: 60,
    meetingPointName: 'Castrelos', city: 'Vigo', latitude: 42.21, longitude: -8.73, paceMinSPerKm: 390, paceMaxSPerKm: 420,
  }

  it('takes the community, the slot, the duration, the point and the pace of her last event', () => {
    expect(defaultValues({ lastEvent: last, communities: [vigo, lugo], now: NOW })).toEqual({
      communityId: 'c1', hostedByCommunity: true, startsAt: '2026-12-08T19:30', timezone: MADRID, durationMin: '60',
      meetingPointName: 'Castrelos', city: 'Vigo', latitude: 42.21, longitude: -8.73, paceMinSPerKm: '390', paceMaxSPerKm: '420',
    })
  })

  it('does not sign as a community where she is no longer a captain, nor use one she left', () => {
    expect(defaultValues({ lastEvent: last, communities: [{ ...vigo, role: 'MEMBER' }], now: NOW }))
      .toMatchObject({ communityId: 'c1', hostedByCommunity: false })
    expect(defaultValues({ lastEvent: last, communities: [lugo], now: NOW })).not.toHaveProperty('communityId')
  })

  it('without a last event, her only community (signed if she is a captain); with several, none', () => {
    expect(defaultValues({ communities: [vigo] })).toEqual({ communityId: 'c1', hostedByCommunity: true })
    expect(defaultValues({ communities: [lugo] })).toEqual({ communityId: 'c2', hostedByCommunity: false })
    expect(defaultValues({ communities: [vigo, lugo] })).toEqual({})
  })

  it('gives the last place for the «Último» chip', () => {
    expect(lastPlaceOf(last)).toEqual({ meetingPointName: 'Castrelos', city: 'Vigo', latitude: 42.21, longitude: -8.73 })
    expect(lastPlaceOf({ ...last, latitude: null })).toBeNull()
    expect(lastPlaceOf(null)).toBeNull()
  })
})

describe('copyValues (T64b)', () => {
  const event = {
    id: 'e-1', title: 'Escaleras + trote 25 min', description: 'Subimos y bajamos', type: 'TRAINING', status: 'CANCELLED',
    startsAt: '2026-12-01T18:30:00Z', endsAt: '2026-12-01T19:15:00Z', timezone: MADRID, durationMin: 45,
    meetingPointName: 'Castrelos', city: 'Vigo', latitude: 42.21, longitude: -8.73, distanceKm: 6, elevationGainM: 120,
    capacity: 12, level: 'BEGINNER', terrain: 'MIXED', paceMinSPerKm: 420, paceMaxSPerKm: 480, noOneLeftBehind: true,
    routeUrl: 'https://strava.com/r/1', communityId: 'c1', hostedByCommunity: true, visibility: 'COMMUNITY', customVisibility: true,
  }
  const captain = [{ id: 'c1', role: 'OWNER' }]

  it('copies everything but the date; repeating proposes the same slot the next week', () => {
    const values = copyValues(event, { communities: captain, repeat: true, now: NOW })
    // Tuesday 1 Dec at 19:30 in Madrid -> Tuesday 8 Dec at 19:30
    expect(values).toEqual(expect.objectContaining({
      title: 'Escaleras + trote 25 min', description: 'Subimos y bajamos', type: 'TRAINING', startsAt: '2026-12-08T19:30', endsAt: '',
      timezone: MADRID, durationMin: '45', meetingPointName: 'Castrelos', city: 'Vigo', latitude: 42.21, longitude: -8.73,
      distanceKm: '6', elevationGainM: '120', capacity: '12', level: 'BEGINNER', terrain: 'MIXED', paceMinSPerKm: '420',
      paceMaxSPerKm: '480', noOneLeftBehind: true, routeUrl: 'https://strava.com/r/1', communityId: 'c1',
      hostedByCommunity: true, visibility: 'COMMUNITY', visibilityCustom: true,
    }))
    expect(values).not.toHaveProperty('status')
  })

  it('repeating her next event proposes the week after it, not the same day', () => {
    const next = { ...event, startsAt: '2026-12-08T18:30:00Z', endsAt: null }
    expect(copyValues(next, { communities: captain, repeat: true, now: NOW }).startsAt).toBe('2026-12-15T19:30')
  })

  it('duplicating keeps the time but leaves the day to choose', () => {
    expect(copyValues(event, { communities: captain, now: NOW }).startsAt).toBe('T19:30')
  })

  it('an old event without a duration carries its length over', () => {
    expect(copyValues({ ...event, durationMin: null }, { communities: captain, now: NOW }).durationMin).toBe('45')
  })

  it('drops a community she can no longer organize in, and signs only where she is a captain (D-054)', () => {
    const away = copyValues(event, { communities: [], now: NOW })
    expect(away).toEqual(expect.objectContaining({ communityId: '', hostedByCommunity: false, visibilityCustom: false }))
    const member = copyValues(event, { communities: [{ id: 'c1', role: 'MEMBER' }], now: NOW })
    expect(member).toEqual(expect.objectContaining({ communityId: 'c1', hostedByCommunity: false }))
  })
})
