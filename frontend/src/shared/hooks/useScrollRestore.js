import { useEffect } from 'react'
import { useLocation, useNavigationType } from 'react-router-dom'

// T97b (as T53d): where she was on a page, per history entry, so «atrás» brings her back to the same height (this tab only)
export const SCROLL_POSITIONS_KEY = 'asaltamontes.scrollPositions'
const MAX_ENTRIES = 20
// The sections load on their own: the page keeps growing for a while after she comes back
const RESTORE_TIMEOUT_MS = 3000
// She moves the page herself: stop putting it back
const USER_EVENTS = ['wheel', 'touchstart', 'pointerdown', 'keydown']

function readPositions() {
  try {
    const parsed = JSON.parse(sessionStorage.getItem(SCROLL_POSITIONS_KEY))
    return parsed && typeof parsed === 'object' ? parsed : {}
  } catch {
    return {}
  }
}

function writePositions(positions) {
  try {
    sessionStorage.setItem(SCROLL_POSITIONS_KEY, JSON.stringify(positions))
  } catch {
    // Without storage she just comes back to the top
  }
}

export function rememberScroll(entryKey, top) {
  const positions = readPositions()
  delete positions[entryKey]
  if (Number.isFinite(top) && top > 0) positions[entryKey] = Math.round(top)
  const keys = Object.keys(positions)
  while (keys.length > MAX_ENTRIES) delete positions[keys.shift()]
  writePositions(positions)
}

export function readRememberedScroll(entryKey) {
  const top = Number(readPositions()[entryKey])
  return Number.isFinite(top) && top > 0 ? top : null
}

/**
 * Keeps the scroll of a page whose content arrives bit by bit (the profile, T97b). On leaving it, the height is saved
 * for that history entry; on coming back to it with «atrás» (or «adelante»), it is put back as the page grows, until
 * it gets there, she touches the page or a few seconds pass. A new visit starts at the top (ScrollToTop).
 */
export default function useScrollRestore() {
  const { key } = useLocation()
  const navigationType = useNavigationType()

  useEffect(() => {
    // Back or forward to this entry: where she was, if she had scrolled
    const target = navigationType === 'POP' ? readRememberedScroll(key) : null
    // The last height she was at; read from the scroll events because, on leaving, the next page may have moved it already
    let top = window.scrollY
    let restoring = target !== null
    let frame = 0
    let observer = null
    let timer = 0

    const onScroll = () => {
      top = window.scrollY
    }
    const stopRestoring = () => {
      if (!restoring) return
      restoring = false
      cancelAnimationFrame(frame)
      clearTimeout(timer)
      observer?.disconnect()
      USER_EVENTS.forEach((type) => window.removeEventListener(type, stopRestoring))
    }
    const attempt = () => {
      if (!restoring) return
      window.scrollTo(0, target)
      top = window.scrollY
      if (Math.abs(top - target) < 2) stopRestoring()
    }
    // After the scroll to the top that every route change does, and again each time the page grows
    const schedule = () => {
      cancelAnimationFrame(frame)
      frame = requestAnimationFrame(attempt)
    }

    window.addEventListener('scroll', onScroll, { passive: true })
    if (restoring) {
      if (typeof ResizeObserver !== 'undefined') {
        observer = new ResizeObserver(schedule)
        observer.observe(document.body)
      }
      USER_EVENTS.forEach((type) => window.addEventListener(type, stopRestoring, { passive: true }))
      timer = setTimeout(stopRestoring, RESTORE_TIMEOUT_MS)
      schedule()
    }

    return () => {
      // Leaving before getting there (or React re-running the effect) keeps the height she had
      const leftAt = restoring ? target : top
      stopRestoring()
      window.removeEventListener('scroll', onScroll)
      rememberScroll(key, leftAt)
    }
  }, [key, navigationType])
}
