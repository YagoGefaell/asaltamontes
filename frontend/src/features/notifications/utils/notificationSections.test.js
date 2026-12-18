import { describe, expect, it } from 'vitest'
import { groupByFreshness } from './notificationSections.js'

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
