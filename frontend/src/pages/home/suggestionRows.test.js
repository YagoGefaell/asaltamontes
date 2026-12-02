import { describe, expect, it } from 'vitest'
import { FIRST_ROW_AFTER, MIN_POSTS_FOR_ROWS, POSTS_BETWEEN_ROWS, suggestionRowAfter } from './suggestionRows'

const both = { users: true, communities: true }
// 1-based positions (after which post) where a row goes, with its kind
const placement = (count, available = both) =>
  Array.from({ length: count }, (_, i) => [i + 1, suggestionRowAfter(i, count, available)]).filter(([, kind]) => kind)

describe('suggestionRowAfter (T29ax)', () => {
  it('puts «Próximas cerca de ti» first in the turns, interleaved like the others (T59b, PR 405)', () => {
    const all = { events: true, users: true, communities: true }
    expect(placement(25, all)).toEqual([[3, 'events'], [10, 'users'], [17, 'communities'], [24, 'events']])
  })

  it('in a short feed only the events show, after the 3rd post or the last one', () => {
    expect(placement(5, { events: true, users: true })).toEqual([[3, 'events']])
    expect(placement(2, { events: true })).toEqual([[2, 'events']])
    expect(placement(5, { events: false, users: true })).toEqual([])
  })

  it.each([0, 3, 5])('puts no rows with %i posts', (count) => {
    expect(placement(count)).toEqual([])
  })

  it('puts the first row after the 3rd post as soon as there are 6', () => {
    expect(MIN_POSTS_FOR_ROWS).toBe(6)
    expect(placement(6)).toEqual([[3, 'users']])
  })

  it('with 20 posts alternates users and communities, spaced out', () => {
    expect(placement(20)).toEqual([[3, 'users'], [10, 'communities'], [17, 'users']])
  })

  it('never puts two rows in a row', () => {
    const positions = placement(200).map(([p]) => p)
    expect(positions[0]).toBe(FIRST_ROW_AFTER)
    positions.slice(1).forEach((p, i) => expect(p - positions[i]).toBe(POSTS_BETWEEN_ROWS))
  })

  it('lets the other kind fill the turn when one has no content', () => {
    expect(placement(20, { users: false, communities: true }).map(([, k]) => k)).toEqual(['communities', 'communities', 'communities'])
    expect(placement(20, { users: true, communities: false }).map(([, k]) => k)).toEqual(['users', 'users', 'users'])
    expect(placement(20, { users: false, communities: false })).toEqual([])
  })
})
