import { describe, expect, it } from 'vitest'
import { groupByDate, sectionKeyOf } from './notificationSections.js'

// 15 de noviembre de 2026, 10:30 en la zona del dispositivo
const now = new Date(2026, 10, 15, 10, 30)
const at = (month, day, hour = 12, minute = 0) => new Date(2026, month, day, hour, minute).toISOString()

describe('sectionKeyOf (T40a)', () => {
  it('splits at midnight, not at 24 hours', () => {
    expect(sectionKeyOf(at(10, 15, 0, 0), now)).toBe('today')
    expect(sectionKeyOf(at(10, 14, 23, 59), now)).toBe('yesterday')
    expect(sectionKeyOf(at(10, 14, 0, 0), now)).toBe('yesterday')
    expect(sectionKeyOf(at(10, 13, 23, 59), now)).toBe('week')
  })

  it('has its limits at day 7 and day 30', () => {
    expect(sectionKeyOf(at(10, 8, 12), now)).toBe('week') // hace 7 días
    expect(sectionKeyOf(at(10, 7, 12), now)).toBe('month') // hace 8
    expect(sectionKeyOf(at(9, 16, 12), now)).toBe('month') // hace 30
    expect(sectionKeyOf(at(9, 15, 12), now)).toBe('older') // hace 31
  })

  it('counts days across a month and a year change', () => {
    expect(sectionKeyOf(new Date(2026, 11, 31, 22).toISOString(), new Date(2027, 0, 1, 8))).toBe('yesterday')
    expect(sectionKeyOf(new Date(2026, 11, 20).toISOString(), new Date(2027, 0, 1, 8))).toBe('month')
  })

  it('keeps a slightly future date (device clock) in today', () => {
    expect(sectionKeyOf(at(10, 16, 1), now)).toBe('today')
  })
})

describe('groupByDate (T40a)', () => {
  const n = (id, iso) => ({ id, createdAt: iso })

  it('does not paint empty sections and keeps the order inside each one', () => {
    const sections = groupByDate([n('a', at(10, 15, 9)), n('b', at(10, 15, 8)), n('c', at(10, 14, 20)), n('d', at(8, 1))], now)
    expect(sections.map((s) => [s.label, s.items.map((i) => i.id)])).toEqual([
      ['Hoy', ['a', 'b']], ['Ayer', ['c']], ['Anteriores', ['d']],
    ])
  })

  it('a page that crosses sections continues the current one without repeating its header', () => {
    const first = [n('a', at(10, 15, 9)), n('b', at(10, 14, 9))]
    const second = [n('c', at(10, 14, 8)), n('d', at(10, 10, 9))]
    const sections = groupByDate([...first, ...second], now)
    expect(sections.map((s) => s.label)).toEqual(['Hoy', 'Ayer', 'Últimos 7 días'])
    expect(sections[1].items.map((i) => i.id)).toEqual(['b', 'c'])
  })

  it('returns nothing for an empty list', () => {
    expect(groupByDate([], now)).toEqual([])
  })
})
