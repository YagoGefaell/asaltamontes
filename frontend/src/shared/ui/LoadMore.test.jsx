import { fireEvent, render, screen } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import LoadMore from './LoadMore.jsx'

describe('LoadMore (T39)', () => {
  const observers = []
  beforeEach(() => {
    observers.length = 0
    globalThis.IntersectionObserver = class {
      constructor(cb) { this.cb = cb; observers.push(this) }
      observe() {}
      disconnect() { this.disconnected = true }
    }
  })
  afterEach(() => { delete globalThis.IntersectionObserver })

  it('asks for the next page by itself when the end comes into view', () => {
    const onLoadMore = vi.fn()
    render(<LoadMore hasMore onLoadMore={onLoadMore} />)

    observers[0].cb([{ isIntersecting: true }])
    expect(onLoadMore).toHaveBeenCalledTimes(1)
  })

  it('keeps the button for the keyboard and to retry', () => {
    const onLoadMore = vi.fn()
    render(<LoadMore hasMore onLoadMore={onLoadMore} label="Cargar más comentarios" />)

    fireEvent.click(screen.getByRole('button', { name: 'Cargar más comentarios' }))
    expect(onLoadMore).toHaveBeenCalledTimes(1)
  })

  it('does not watch while a page is loading, and shows nothing at the end', () => {
    const { rerender } = render(<LoadMore hasMore loading onLoadMore={vi.fn()} />)
    expect(observers).toHaveLength(0)

    rerender(<LoadMore hasMore={false} onLoadMore={vi.fn()} />)
    expect(screen.queryByRole('button')).toBeNull()
  })
})
