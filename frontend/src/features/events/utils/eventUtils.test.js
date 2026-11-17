import { describe, expect, it } from 'vitest'
import { dateRange, hasActiveFilters, EMPTY_FILTERS } from './eventFilters.js'
import { directionsUrl, formatDateBadge, formatDistance, formatEventDateTime, formatPlaces, formatViewerDateTime, isFull, groupEventsByDay } from './eventFormat.js'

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
    expect(formatDateBadge('2026-10-24T07:30:00Z', 'Europe/Madrid', 'es-ES')).toEqual({ day: '24', month: 'oct' })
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

describe('date presets', () => {
  const at = (iso) => new Date(iso)

  it('"hoy" ends at the next local midnight', () => {
    const now = at('2026-10-22T10:00:00')
    const { from, to } = dateRange('today', now)
    expect(from).toBe(now.toISOString())
    expect(to).toBe(at('2026-10-23T00:00:00').toISOString())
  })

  it('"este finde" from a weekday is Saturday 00:00 to Monday 00:00', () => {
    const { from, to } = dateRange('weekend', at('2026-10-22T10:00:00')) // Thursday
    expect(from).toBe(at('2026-10-24T00:00:00').toISOString())
    expect(to).toBe(at('2026-10-26T00:00:00').toISOString())
  })

  it('"este finde" on Sunday starts now and ends on Monday', () => {
    const now = at('2026-10-25T11:00:00') // Sunday
    const { from, to } = dateRange('weekend', now)
    expect(from).toBe(now.toISOString())
    expect(to).toBe(at('2026-10-26T00:00:00').toISOString())
  })

  it('"30 días" and the default', () => {
    const now = at('2026-10-22T10:00:00')
    expect(dateRange('30d', now).to).toBe(at('2026-11-21T10:00:00').toISOString())
    expect(dateRange('all', now)).toEqual({})
  })

  it('detects active filters', () => {
    expect(hasActiveFilters(EMPTY_FILTERS)).toBe(false)
    expect(hasActiveFilters({ ...EMPTY_FILTERS, mine: true })).toBe(true)
    expect(hasActiveFilters({ ...EMPTY_FILTERS, city: '  ' })).toBe(false)
  })
})

describe('groupEventsByDay', () => {
  const now = new Date('2026-11-13T09:00:00Z')
  const at = (iso, extra = {}) => ({ id: iso + JSON.stringify(extra), startsAt: iso, timezone: 'Europe/Madrid', ...extra })

  it('puts the ones in progress under «Ahora», then Hoy, Mañana and the weekday', () => {
    const sections = groupEventsByDay([
      at('2026-11-13T06:00:00Z', { inProgress: true }),
      at('2026-11-13T17:00:00Z'),
      at('2026-11-13T18:00:00Z'),
      at('2026-11-14T08:00:00Z'),
      at('2026-11-21T08:00:00Z'),
    ], now, 'es-ES')
    expect(sections.map((s) => s.label)).toEqual(['Ahora', 'Hoy', 'Mañana', 'sábado, 21 de noviembre'])
    expect(sections.map((s) => s.events.length)).toEqual([1, 2, 1, 1])
  })

  it('judges the day at the place of the event, not at the viewer', () => {
    // 23:30 in Madrid on the 13th is already the 14th in Tokyo; the label follows the event's own zone
    const sections = groupEventsByDay([at('2026-11-13T22:30:00Z', { timezone: 'Europe/Madrid' })], now, 'es-ES')
    expect(sections[0].label).toBe('Hoy')
  })

  it('is empty for no events', () => {
    expect(groupEventsByDay([], now)).toEqual([])
  })
})
