import { act, renderHook } from '@testing-library/react'
import { afterEach, describe, expect, it } from 'vitest'
import useInboxFilter, { inboxKey } from './useInboxFilter'
import { storage } from '../../../utils/helpers'

describe('useInboxFilter (T67)', () => {
  afterEach(() => window.localStorage.clear())

  it('starts on «Quedadas» and remembers her last choice, per user', () => {
    const { result } = renderHook(({ user }) => useInboxFilter(user), { initialProps: { user: 'ana' } })
    expect(result.current[0]).toBe('EVENTS')

    act(() => result.current[1]('PRIVATE'))
    expect(result.current[0]).toBe('PRIVATE')
    expect(window.localStorage.getItem(inboxKey('ana'))).toBe('PRIVATE')

    // Later, in the same browser: her choice; another account: its own
    expect(renderHook(() => useInboxFilter('ana')).result.current[0]).toBe('PRIVATE')
    expect(renderHook(() => useInboxFilter('bea')).result.current[0]).toBe('EVENTS')
  })

  it('ignores garbage, survives a reload and goes away on logout', () => {
    window.localStorage.setItem(inboxKey('ana'), 'COMMUNITY')
    expect(renderHook(() => useInboxFilter('ana')).result.current[0]).toBe('EVENTS')

    window.localStorage.setItem(inboxKey('ana'), 'PRIVATE')
    storage.clearAppData({ keepUserData: true })
    expect(window.localStorage.getItem(inboxKey('ana'))).toBe('PRIVATE')
    storage.clearAppData()
    expect(window.localStorage.getItem(inboxKey('ana'))).toBeNull()
  })
})
