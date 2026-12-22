import { renderHook, waitFor } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('../services/events.service.js', () => ({ getEventsRequest: vi.fn() }))

import { getEventsRequest } from '../services/events.service.js'
import { MAX_PAGES, PAGE_SIZE, useMonthEvents } from './useMonthEvents.js'

const month = { year: 2026, month: 11 }
const page = (n, start) => Array.from({ length: n }, (_, i) => ({ id: `e${start + i}` }))

beforeEach(() => getEventsRequest.mockReset())

describe('useMonthEvents', () => {
  it('asks for pages of the size the server allows', async () => {
    getEventsRequest.mockResolvedValue({ items: page(3, 0), hasMore: false })
    const { result } = renderHook(() => useMonthEvents(month, false))
    await waitFor(() => expect(result.current.loading).toBe(false))
    expect(PAGE_SIZE).toBe(50)
    expect(getEventsRequest).toHaveBeenCalledWith(expect.objectContaining({ page: 0, size: 50 }))
  })

  it('keeps paging past 250 events so the last days of a busy month keep their dots', async () => {
    getEventsRequest.mockImplementation(({ page: p } = {}) =>
      Promise.resolve({ items: page(PAGE_SIZE, p * PAGE_SIZE), hasMore: p < 7 }))
    const { result } = renderHook(() => useMonthEvents(month, false))
    await waitFor(() => expect(result.current.loading).toBe(false))
    expect(getEventsRequest).toHaveBeenCalledTimes(8)
    expect(result.current.events).toHaveLength(400)
    expect(result.current.events.at(-1).id).toBe('e399')
  })

  it('stops on an empty page even if the server still says there is more', async () => {
    getEventsRequest.mockResolvedValueOnce({ items: page(2, 0), hasMore: true })
    getEventsRequest.mockResolvedValueOnce({ items: [], hasMore: true })
    const { result } = renderHook(() => useMonthEvents(month, false))
    await waitFor(() => expect(result.current.loading).toBe(false))
    expect(getEventsRequest).toHaveBeenCalledTimes(2)
    expect(result.current.events).toHaveLength(2)
  })

  it('caps a runaway loop', async () => {
    getEventsRequest.mockImplementation(({ page: p } = {}) => Promise.resolve({ items: page(1, p), hasMore: true }))
    const { result } = renderHook(() => useMonthEvents(month, false))
    await waitFor(() => expect(result.current.loading).toBe(false))
    expect(getEventsRequest).toHaveBeenCalledTimes(MAX_PAGES)
  })
})
