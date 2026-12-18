import { describe, expect, it } from 'vitest'
import { groupByFreshness, isRecentForFollowBack } from './notificationSections.js'

describe('groupByFreshness (T117)', () => {
  const n = (id, unread) => ({ id, unread })
  const isNew = (notification) => notification.unread

  it('splits into «Nuevas» and «Anteriores» keeping the order inside each one', () => {
    const sections = groupByFreshness([n('a', true), n('b', false), n('c', true), n('d', false)], isNew)
    expect(sections.map((s) => [s.label, s.items.map((i) => i.id)])).toEqual([
      ['Nuevas', ['a', 'c']], ['Anteriores', ['b', 'd']],
    ])
  })

  it('with only one kind there is a single section and no header', () => {
    expect(groupByFreshness([n('a', false), n('b', false)], isNew)).toEqual([
      { key: 'older', label: null, items: [n('a', false), n('b', false)] },
    ])
    expect(groupByFreshness([n('a', true)], isNew)).toEqual([{ key: 'new', label: null, items: [n('a', true)] }])
  })

  it('a new page of old ones continues «Anteriores» without repeating it', () => {
    const sections = groupByFreshness([n('a', true), n('b', false), n('c', false)], isNew)
    expect(sections.map((s) => s.label)).toEqual(['Nuevas', 'Anteriores'])
    expect(sections[1].items.map((i) => i.id)).toEqual(['b', 'c'])
  })

  it('returns nothing for an empty list', () => {
    expect(groupByFreshness([], isNew)).toEqual([])
  })
})

describe('isRecentForFollowBack (T113)', () => {
  const now = Date.parse('2026-12-18T12:00:00Z')

  it('is true within the last 30 days and false after', () => {
    expect(isRecentForFollowBack('2026-12-01T12:00:00Z', now)).toBe(true)
    expect(isRecentForFollowBack('2026-11-18T11:00:00Z', now)).toBe(false)
  })

  it('is false without a valid date', () => {
    expect(isRecentForFollowBack(undefined, now)).toBe(false)
  })
})
