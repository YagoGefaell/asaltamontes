import { describe, expect, it } from 'vitest'
import { directionsUrl, formatDateBadge, formatDistance, formatEventDateTime, formatPlaces, formatRepeat, formatViewerDateTime, hasStarted, isFull, isMine } from './eventFormat.js'

describe('formatRepeat (T80)', () => {
  it('says the day and how often, only while it repeats', () => {
    expect(formatRepeat({ active: true, frequency: 'WEEKLY', dayOfWeek: 'TUESDAY' })).toBe('Se repite cada martes')
    expect(formatRepeat({ active: true, frequency: 'BIWEEKLY', dayOfWeek: 'SATURDAY' })).toBe('Se repite cada dos sábados')
    expect(formatRepeat({ active: false, frequency: 'WEEKLY', dayOfWeek: 'TUESDAY' })).toBeNull()
    expect(formatRepeat(null)).toBeNull()
  })
})

describe('formatting', () => {
  it('formats the date in Spanish in the event zone', () => {
    // 07:30 UTC is 09:30 in Madrid in October (CEST)
    const text = formatEventDateTime('2026-10-24T07:30:00Z', 'Europe/Madrid', 'es-ES')
    expect(text).toContain('sábado')
    expect(text).toContain('24 de octubre')
    expect(text).toContain('09:30')
  })

  it('shows the zone only when it differs from the browser', () => {
    const own = Intl.DateTimeFormat().resolvedOptions().timeZone
    expect(formatEventDateTime('2026-10-24T07:30:00Z', own)).not.toContain('(')
    const other = own === 'Asia/Tokyo' ? 'America/Lima' : 'Asia/Tokyo'
    expect(formatEventDateTime('2026-10-24T07:30:00Z', other)).toContain(`(${other})`)
  })

  it('adds the viewer\'s own time only when her zone differs from the event\'s', () => {
    // 07:30 UTC: 09:30 in Madrid (CEST), 02:30 in Bogota
    const iso = '2026-10-24T07:30:00Z'
    expect(formatViewerDateTime(iso, 'Europe/Madrid', 'es-ES', 'Europe/Madrid')).toBe('')
    const mine = formatViewerDateTime(iso, 'Europe/Madrid', 'es-ES', 'America/Bogota')
    expect(mine).toContain('02:30')
    expect(mine).toContain('24')
    // The event line names its zone when it is not the viewer's
    expect(formatEventDateTime(iso, 'Europe/Madrid', 'es-ES', 'America/Bogota')).toContain('(Europe/Madrid)')
    expect(formatEventDateTime(iso, 'Europe/Madrid', 'es-ES', 'Europe/Madrid')).not.toContain('(')
  })

  it('formats with the locale it is given (nothing fixed to Spain)', () => {
    expect(formatEventDateTime('2026-10-24T07:30:00Z', 'Europe/Madrid', 'en-US', 'Europe/Madrid')).toContain('Saturday')
    expect(formatDistance(12.5, 1800, 'en-US')).toBe('12.5 km · 1,800 m+')
  })

  it('does not break with an unknown zone', () => {
    expect(() => formatEventDateTime('2026-10-24T07:30:00Z', 'Nope/Nowhere')).not.toThrow()
  })

  it('builds the date badge', () => {
    const now = Date.parse('2026-10-01T10:00:00Z')
    expect(formatDateBadge('2026-10-24T07:30:00Z', 'Europe/Madrid', 'es-ES', now)).toEqual({ day: '24', month: 'oct', weekday: 'sáb', year: null })
  })

  it('formats distance, places and fullness', () => {
    expect(formatDistance(12.5, 800, 'es-ES')).toBe('12,5 km · 800 m+')
    expect(formatDistance(null, null)).toBe('')
    expect(formatPlaces(7, 12)).toBe('7/12')
    expect(formatPlaces(3, null)).toBe('3 apuntadas')
    expect(isFull({ capacity: 2, attendeeCount: 2 })).toBe(true)
    expect(isFull({ capacity: null, attendeeCount: 99 })).toBe(false)
  })

  it('links to the directions with lat/lng', () => {
    expect(directionsUrl(40.4, -3.7)).toContain('destination=40.4,-3.7')
  })
})

describe('hasStarted (T56a)', () => {
  const now = Date.parse('2026-11-19T10:00:00Z')
  it('is false before the start', () => {
    expect(hasStarted({ status: 'SCHEDULED', startsAt: '2026-11-19T10:01:00Z' }, now)).toBe(false)
  })
  it('is true from the start, in progress and finished', () => {
    expect(hasStarted({ status: 'SCHEDULED', startsAt: '2026-11-19T10:00:00Z' }, now)).toBe(true)
    expect(hasStarted({ status: 'SCHEDULED', inProgress: true }, now)).toBe(true)
    expect(hasStarted({ status: 'FINISHED' }, now)).toBe(true)
  })
  it('is false without a start date to judge by', () => {
    expect(hasStarted({ status: 'SCHEDULED' }, now)).toBe(false)
  })
})

describe('isMine (T56b)', () => {
  it('is hers when she organizes it, goes or waits for a place', () => {
    expect(isMine({ organizerUsername: 'ana' }, 'ana')).toBe(true)
    expect(isMine({ organizerUsername: 'otra', myStatus: 'GOING' }, 'ana')).toBe(true)
    expect(isMine({ organizerUsername: 'otra', myStatus: 'WAITLIST' }, 'ana')).toBe(true)
  })
  it('is not hers otherwise, nor without a session', () => {
    expect(isMine({ organizerUsername: 'otra', myStatus: null }, 'ana')).toBe(false)
    expect(isMine({ organizerUsername: 'ana' }, undefined)).toBe(false)
  })
})

