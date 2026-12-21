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

  // BUG-206: a new observer reports at once while the end is still in view, so a failed page was asked for again and again.
  it('does not ask again by itself after a failed page until the end leaves and comes back into view', () => {
    const onLoadMore = vi.fn()
    const { rerender } = render(<LoadMore hasMore onLoadMore={onLoadMore} />)
    observers[0].cb([{ isIntersecting: true }])
    rerender(<LoadMore hasMore loading onLoadMore={onLoadMore} />)
    rerender(<LoadMore hasMore onLoadMore={onLoadMore} />) // the page failed: still more, nothing moved

    observers.at(-1).cb([{ isIntersecting: true }])
    expect(onLoadMore).toHaveBeenCalledTimes(1)

    observers.at(-1).cb([{ isIntersecting: false }])
    observers.at(-1).cb([{ isIntersecting: true }])
    expect(onLoadMore).toHaveBeenCalledTimes(2)
  })

  it('keeps going by itself after a page that loaded if the end is still in view', () => {
    const onLoadMore = vi.fn()
    const { container, rerender } = render(<LoadMore hasMore onLoadMore={onLoadMore} />)
    observers[0].cb([{ isIntersecting: true }])
    rerender(<LoadMore hasMore loading onLoadMore={onLoadMore} />)
    Object.defineProperty(container.querySelector('.load-more'), 'offsetTop', { configurable: true, value: 900 })
    rerender(<LoadMore hasMore onLoadMore={onLoadMore} />) // the page loaded: the list grew above the end

    observers.at(-1).cb([{ isIntersecting: true }])
    expect(onLoadMore).toHaveBeenCalledTimes(2)
  })

  it('does not watch while a page is loading, and shows nothing at the end', () => {
    const { rerender } = render(<LoadMore hasMore loading onLoadMore={vi.fn()} />)
    expect(observers).toHaveLength(0)

    rerender(<LoadMore hasMore={false} onLoadMore={vi.fn()} />)
    expect(screen.queryByRole('button')).toBeNull()
  })
})
