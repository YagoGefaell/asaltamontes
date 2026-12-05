import { describe, expect, it } from 'vitest'
import { keepReturnTo, returnTo } from './returnTo.js'

const EVENT = '/events/01a18240-696f-77af-af2f-ba9d6b6e5e6b'

describe('returnTo (T60b)', () => {
  it('goes back to an event of the app', () => {
    expect(returnTo({ from: EVENT })).toBe(EVENT)
  })

  it('anything else goes to Home: no open redirect', () => {
    for (const from of [undefined, null, 42, '', '/admin', '//evil.example', 'https://evil.example' + EVENT,
      EVENT + '/../../admin', EVENT + '?x=1']) {
      expect(returnTo({ from })).toBe('/home')
    }
    expect(returnTo(undefined)).toBe('/home')
  })

  it('carries the event on to the other access page, and nothing when there is none', () => {
    expect(keepReturnTo({ from: EVENT, googleSignup: {} })).toEqual({ from: EVENT })
    expect(keepReturnTo({ from: '//evil.example' })).toBeUndefined()
    expect(keepReturnTo(null)).toBeUndefined()
  })
})
