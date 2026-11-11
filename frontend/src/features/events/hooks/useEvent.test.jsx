import { act, renderHook } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('../services/events.service.js', () => ({ getEventRequest: vi.fn() }))

import { getEventRequest } from '../services/events.service.js'
import { useEvent } from './useEvent.js'

const deferred = () => {
  let resolve, reject
  const promise = new Promise((res, rej) => { resolve = res; reject = rej })
  return { promise, resolve, reject }
}

beforeEach(() => getEventRequest.mockReset())

function setup() {
  const first = deferred()
  const second = deferred()
  getEventRequest.mockReturnValueOnce(first.promise).mockReturnValueOnce(second.promise)
  const hook = renderHook(({ id }) => useEvent(id), { initialProps: { id: 'a' } })
  hook.rerender({ id: 'b' })
  return { first, second, result: hook.result }
}

describe('useEvent', () => {
  it('ignores a late answer for the previous id', async () => {
    const { first, second, result } = setup()
    await act(async () => { second.resolve({ id: 'b' }) })
    expect(result.current.event).toEqual({ id: 'b' })
    await act(async () => { first.resolve({ id: 'a' }) })
    expect(result.current.event).toEqual({ id: 'b' })
    expect(result.current.loading).toBe(false)
  })

  it('keeps loading while only the stale answer has arrived', async () => {
    const { first, result } = setup()
    await act(async () => { first.resolve({ id: 'a' }) })
    expect(result.current.event).toBeNull()
    expect(result.current.loading).toBe(true)
  })

  it('ignores a late error for the previous id', async () => {
    const { first, second, result } = setup()
    await act(async () => { second.resolve({ id: 'b' }) })
    await act(async () => { first.reject(new Error('boom')) })
    expect(result.current.event).toEqual({ id: 'b' })
    expect(result.current.error).toBeNull()
  })
})
