import { describe, expect, it } from 'vitest'
import { formatDateBadge, formatEventDateTime, formatPaceRange, formatViewerDateTime, formatWhen, formatSoon, eventTypeLabel } from './eventFormat.js'

// Monday 1 December 2026, 10:00 in Madrid
const NOW = Date.parse('2026-12-01T09:00:00Z')
const at = (iso) => formatWhen(iso, 'Europe/Madrid', 'es-ES', NOW)

describe('formatWhen (T58b, UX-3)', () => {
  it('says today and tomorrow with the time', () => {
    expect(at('2026-12-01T18:30:00Z')).toBe('Hoy 19:30')
    expect(at('2026-12-02T08:30:00Z')).toBe('Mañana 9:30')
  })

  it('names the weekday later this week and counts days into the next one', () => {
    expect(at('2026-12-06T08:00:00Z')).toBe('Este domingo 9:00')
    expect(at('2026-12-07T07:00:00Z')).toBe('En 6 días · 8:00')
  })

  it('gives the date after a week, with the year only when it is not this one (A-1, BUG-149)', () => {
    expect(at('2026-12-20T09:00:00Z')).toBe('Domingo 20 dic · 10:00')
    expect(at('2027-03-07T09:00:00Z')).toBe('Domingo 7 mar 2027 · 10:00')
  })

  it('counts days at the event zone, not the viewer one', () => {
    // 23:30 in Madrid on the 1st is already the 2nd in Tokyo
    expect(formatWhen('2026-12-01T22:30:00Z', 'Europe/Madrid', 'es-ES', NOW)).toBe('Hoy 23:30')
    expect(formatWhen('2026-12-01T22:30:00Z', 'Asia/Tokyo', 'es-ES', NOW)).toBe('Mañana 7:30')
  })
})

describe('year in the dates (A-1, BUG-149)', () => {
  it('the badge carries the year only for another year', () => {
    expect(formatDateBadge('2026-12-02T08:30:00Z', 'Europe/Madrid', 'es-ES', NOW)).toEqual({ day: '2', month: 'dic', weekday: 'mié', year: null })
    expect(formatDateBadge('2027-03-07T09:00:00Z', 'Europe/Madrid', 'es-ES', NOW).year).toBe('2027')
  })

  it('the detail line too', () => {
    expect(formatEventDateTime('2027-03-07T09:00:00Z', 'Europe/Madrid', 'es-ES', 'Europe/Madrid', NOW)).toContain('2027')
    expect(formatEventDateTime('2026-12-20T09:00:00Z', 'Europe/Madrid', 'es-ES', 'Europe/Madrid', NOW)).not.toContain('2026')
    expect(formatViewerDateTime('2027-03-07T09:00:00Z', 'Europe/Madrid', 'es-ES', 'America/Bogota', NOW)).toContain('2027')
  })

  it('New Year’s Eve at the event zone decides the year', () => {
    const lastDay = Date.parse('2026-12-31T12:00:00Z')
    // 1 January 00:30 in Madrid is still 31 December in UTC
    expect(formatDateBadge('2026-12-31T23:30:00Z', 'Europe/Madrid', 'es-ES', lastDay).year).toBe('2027')
  })
})

describe('formatPaceRange', () => {
  it('shows the range, one end, or nothing', () => {
    expect(formatPaceRange(390, 420)).toBe('6:30–7:00 min/km')
    expect(formatPaceRange(390, null)).toBe('6:30 min/km')
    expect(formatPaceRange(null, null)).toBe('')
  })
})

describe('formatSoon (T124)', () => {
  const soon = (iso) => formatSoon(iso, 'Europe/Madrid', 'es-ES', NOW)

  it('only says it when it adds to the full date: within the next week', () => {
    expect(soon('2026-12-01T18:30:00Z')).toBe('Hoy 19:30')
    expect(soon('2026-12-02T08:30:00Z')).toBe('Mañana 9:30')
    expect(soon('2026-12-06T08:00:00Z')).toBe('Este domingo 9:00')
    expect(soon('2026-12-07T07:00:00Z')).toBe('En 6 días · 8:00')
  })

  it('is null for a past event or one a week or more ahead', () => {
    expect(soon('2026-11-30T09:00:00Z')).toBeNull()
    expect(soon('2026-12-08T09:00:00Z')).toBeNull()
  })
})

describe('eventTypeLabel (T124, Q-6)', () => {
  it('says «Entreno» when no community organizes it', () => {
    expect(eventTypeLabel({ type: 'TRAINING', hostedByCommunity: false })).toBe('Entreno')
    expect(eventTypeLabel({ type: 'TRAINING', hostedByCommunity: true })).toBe('Entreno de comunidad')
    expect(eventTypeLabel({ type: 'MEETUP' })).toBe('Salida abierta')
  })
})
