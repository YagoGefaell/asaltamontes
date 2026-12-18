import { describe, expect, it } from 'vitest'
import { keepReturnTo, returnTo } from './returnTo.js'

const EVENT = '/events/01a18240-696f-77af-af2f-ba9d6b6e5e6b'
const CHAT = '/messages?conversation=01a18240-696f-77af-af2f-ba9d6b6e5e6b'

describe('returnTo (T60b, BUG-140)', () => {
  it('goes back to an event of the app', () => {
    expect(returnTo({ from: EVENT })).toBe(EVENT)
  })

  it('goes back to any address of the app, with its query: a chat opened from a push notice', () => {
    expect(returnTo({ from: CHAT })).toBe(CHAT)
    expect(returnTo({ from: '/communities/some-club#top' })).toBe('/communities/some-club#top')
  })

  it('normalises the path before deciding', () => {
    expect(returnTo({ from: EVENT + '/../../settings' })).toBe('/settings')
    expect(returnTo({ from: '/home/../login' })).toBe('/home')
  })

  it('anything else goes to Home: no open redirect, no access page, no API', () => {
    for (const from of [undefined, null, 42, '', '//evil.example', '/\\evil.example', 'https://evil.example' + EVENT,
      'javascript:alert(1)', '/api/users/me', '/access', '/login?x=1', '/register', '/LOGIN', '/forgot-password', '/a\nb']) {
      expect(returnTo({ from })).toBe('/home')
    }
    expect(returnTo(undefined)).toBe('/home')
  })

  it('carries the address on to the other access page, and nothing when there is none', () => {
    expect(keepReturnTo({ from: EVENT, googleSignup: {} })).toEqual({ from: EVENT })
    expect(keepReturnTo({ from: CHAT })).toEqual({ from: CHAT })
    expect(keepReturnTo({ from: '//evil.example' })).toBeUndefined()
    expect(keepReturnTo(null)).toBeUndefined()
  })
})
