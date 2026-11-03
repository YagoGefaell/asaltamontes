import { act, renderHook } from '@testing-library/react'
import { beforeEach, describe, expect, it } from 'vitest'
import { MAX_RECENTS, recentKey, useRecentSearches } from './useRecentSearches.js'

const KEY = recentKey('ana')

describe('useRecentSearches', () => {
  beforeEach(() => window.localStorage.clear())

  it('keeps the most recent first without duplicates and ignores tiny terms', () => {
    const { result } = renderHook(() => useRecentSearches('ana'))
    act(() => { result.current.add('laura'); result.current.add('x'); result.current.add('marta'); result.current.add('LAURA') })
    expect(result.current.recents).toEqual(['LAURA', 'marta'])
    expect(JSON.parse(window.localStorage.getItem(KEY))).toEqual(['LAURA', 'marta'])
  })

  it('caps the list', () => {
    const { result } = renderHook(() => useRecentSearches('ana'))
    act(() => { for (let i = 0; i < MAX_RECENTS + 3; i++) result.current.add(`term ${i}`) })
    expect(result.current.recents).toHaveLength(MAX_RECENTS)
  })

  it('survives corrupt storage', () => {
    window.localStorage.setItem(KEY, '{nope')
    const { result } = renderHook(() => useRecentSearches('ana'))
    expect(result.current.recents).toEqual([])
  })

  it('clears', () => {
    window.localStorage.setItem(KEY, JSON.stringify(['ana']))
    const { result } = renderHook(() => useRecentSearches('ana'))
    act(() => result.current.clear())
    expect(result.current.recents).toEqual([])
  })

  it('keeps one list per user (BUG-96)', () => {
    window.localStorage.setItem(KEY, JSON.stringify(['ana busca']))
    const { result, rerender } = renderHook(({ user }) => useRecentSearches(user), { initialProps: { user: 'marta' } })
    expect(result.current.recents).toEqual([])
    act(() => result.current.add('marta busca'))
    expect(JSON.parse(window.localStorage.getItem(recentKey('marta')))).toEqual(['marta busca'])

    rerender({ user: 'ana' })
    expect(result.current.recents).toEqual(['ana busca'])
  })

  it('is empty and writes nothing until the username is known', () => {
    const { result, rerender } = renderHook(({ user }) => useRecentSearches(user), { initialProps: { user: undefined } })
    act(() => result.current.add('laura'))
    expect(result.current.recents).toEqual([])
    expect(window.localStorage.length).toBe(0)

    window.localStorage.setItem(KEY, JSON.stringify(['marta']))
    rerender({ user: 'ana' })
    expect(result.current.recents).toEqual(['marta'])
  })
})
