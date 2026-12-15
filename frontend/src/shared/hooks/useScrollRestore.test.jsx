import { act, fireEvent, render, screen } from '@testing-library/react'
import { MemoryRouter, Route, Routes, useNavigate } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import useScrollRestore, { SCROLL_POSITIONS_KEY, readRememberedScroll, rememberScroll } from './useScrollRestore.js'

function Page() {
  useScrollRestore()
  const navigate = useNavigate()
  return (
    <>
      <button onClick={() => navigate('/detail')}>ir</button>
      <button onClick={() => navigate('/page')}>otra vez</button>
    </>
  )
}

function Detail() {
  const navigate = useNavigate()
  return <button onClick={() => navigate(-1)}>atrás</button>
}

const renderApp = () => render(
  <MemoryRouter initialEntries={['/page']}>
    <Routes>
      <Route path="/page" element={<Page />} />
      <Route path="/detail" element={<Detail />} />
    </Routes>
  </MemoryRouter>,
)

// jsdom does not scroll: a fake window.scrollY that scrollTo moves, as far as the page is tall
let scrollY
let pageHeight
const scrollWindow = (top) => {
  scrollY = Math.min(top, pageHeight)
  fireEvent.scroll(window)
}

beforeEach(() => {
  sessionStorage.clear()
  scrollY = 0
  pageHeight = 5000
  vi.spyOn(window, 'scrollY', 'get').mockImplementation(() => scrollY)
  vi.spyOn(window, 'scrollTo').mockImplementation((_, top) => scrollWindow(top))
  vi.spyOn(window, 'requestAnimationFrame').mockImplementation((callback) => setTimeout(callback, 0))
  vi.spyOn(window, 'cancelAnimationFrame').mockImplementation((id) => clearTimeout(id))
  vi.useFakeTimers()
})

afterEach(() => {
  vi.useRealTimers()
  vi.restoreAllMocks()
  vi.unstubAllGlobals()
})

const goToDetailAt = (top) => {
  act(() => scrollWindow(top))
  fireEvent.click(screen.getByText('ir'))
  // The next page starts at the top (ScrollToTop)
  act(() => scrollWindow(0))
}

describe('useScrollRestore (T97b)', () => {
  it('brings her back to the same height with «atrás»', () => {
    renderApp()
    goToDetailAt(1200)
    fireEvent.click(screen.getByText('atrás'))
    act(() => vi.advanceTimersByTime(20))
    expect(scrollY).toBe(1200)
  })

  it('keeps trying while the page grows, until it gets there', () => {
    let grow
    vi.stubGlobal('ResizeObserver', class {
      constructor(callback) { grow = callback }
      observe() {}
      disconnect() {}
    })
    renderApp()
    goToDetailAt(1200)
    pageHeight = 300
    fireEvent.click(screen.getByText('atrás'))
    act(() => vi.advanceTimersByTime(20))
    expect(scrollY).toBe(300)

    pageHeight = 5000
    act(() => grow())
    act(() => vi.advanceTimersByTime(20))
    expect(scrollY).toBe(1200)
  })

  it('stops putting it back as soon as she touches the page', () => {
    let grow
    vi.stubGlobal('ResizeObserver', class {
      constructor(callback) { grow = callback }
      observe() {}
      disconnect() {}
    })
    renderApp()
    goToDetailAt(1200)
    pageHeight = 300
    fireEvent.click(screen.getByText('atrás'))
    act(() => vi.advanceTimersByTime(20))
    fireEvent.touchStart(window)
    act(() => scrollWindow(100))

    pageHeight = 5000
    act(() => grow())
    act(() => vi.advanceTimersByTime(20))
    expect(scrollY).toBe(100)
  })

  it('gives up after a few seconds if the page never gets that tall', () => {
    let grow
    vi.stubGlobal('ResizeObserver', class {
      constructor(callback) { grow = callback }
      observe() {}
      disconnect() {}
    })
    renderApp()
    goToDetailAt(1200)
    pageHeight = 300
    fireEvent.click(screen.getByText('atrás'))
    act(() => vi.advanceTimersByTime(3000))
    pageHeight = 5000
    act(() => grow())
    act(() => vi.advanceTimersByTime(20))
    expect(scrollY).toBe(300)
  })

  it('starts at the top on a new visit to the page', () => {
    renderApp()
    goToDetailAt(1200)
    // From the detail, a link to the page (a new history entry), not «atrás»
    fireEvent.click(screen.getByText('atrás'))
    act(() => vi.advanceTimersByTime(20))
    fireEvent.click(screen.getByText('otra vez'))
    act(() => scrollWindow(0))
    act(() => vi.advanceTimersByTime(20))
    expect(scrollY).toBe(0)
  })
})

describe('remembered heights', () => {
  it('keeps one per history entry and forgets the top', () => {
    rememberScroll('a', 800)
    rememberScroll('b', 0)
    expect(readRememberedScroll('a')).toBe(800)
    expect(readRememberedScroll('b')).toBeNull()
    expect(JSON.parse(sessionStorage.getItem(SCROLL_POSITIONS_KEY))).toEqual({ a: 800 })
  })

  it('keeps only the latest entries', () => {
    for (let i = 1; i <= 25; i += 1) rememberScroll(`k${i}`, i * 10)
    expect(readRememberedScroll('k1')).toBeNull()
    expect(readRememberedScroll('k25')).toBe(250)
    expect(Object.keys(JSON.parse(sessionStorage.getItem(SCROLL_POSITIONS_KEY)))).toHaveLength(20)
  })

  it('survives broken storage', () => {
    sessionStorage.setItem(SCROLL_POSITIONS_KEY, '{oops')
    expect(readRememberedScroll('a')).toBeNull()
    rememberScroll('a', 50)
    expect(readRememberedScroll('a')).toBe(50)
  })
})
