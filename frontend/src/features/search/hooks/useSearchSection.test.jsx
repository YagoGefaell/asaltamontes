import { act, renderHook, waitFor } from '@testing-library/react'
import { describe, expect, it, vi } from 'vitest'
import { useSearchSection } from './useSearchSection.js'

const page = (from, to) => Array.from({ length: to - from }, (_, i) => ({ id: `e${from + i}` }))

describe('useSearchSection', () => {
  it('keeps the loaded items and hasMore when the next page fails, and retries only that page (BUG-223)', async () => {
    const fetchPage = vi.fn()
      .mockResolvedValueOnce({ items: page(0, 2), hasMore: true })
      .mockRejectedValueOnce(new Error('Sin conexión'))
      .mockResolvedValueOnce({ items: page(2, 3), hasMore: false })
    const { result } = renderHook(() => useSearchSection(fetchPage, 'k'))
    await waitFor(() => expect(result.current.items).toHaveLength(2))

    await act(() => result.current.loadMore())
    expect(result.current.items).toHaveLength(2)
    expect(result.current.hasMore).toBe(true)
    expect(result.current.error).toBe('Sin conexión')

    await act(() => result.current.loadMore())
    expect(fetchPage).toHaveBeenLastCalledWith(1)
    expect(result.current.items.map((item) => item.id)).toEqual(['e0', 'e1', 'e2'])
    expect(result.current.hasMore).toBe(false)
    expect(result.current.error).toBeNull()
  })

  it('empties the list when the first page fails', async () => {
    const fetchPage = vi.fn().mockRejectedValueOnce(new Error('Sin conexión'))
    const { result } = renderHook(() => useSearchSection(fetchPage, 'k'))
    await waitFor(() => expect(result.current.error).toBe('Sin conexión'))
    expect(result.current.items).toEqual([])
    expect(result.current.hasMore).toBe(false)
  })
})
