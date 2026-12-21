import { useEffect, useRef } from 'react'

/**
 * Ref for the element at the end of a list: calls `onReach` when it scrolls into view (infinite list).
 *
 * The observer is recreated each time `enabled` comes back (after every page), and a new observer reports at once
 * if the element is still in view. That is wanted after a page that loaded (a short page leaves the end in view, so
 * the next one is asked for), but not after one that failed: nothing has changed, so it would retry in a loop
 * (BUG-206). So, once it has fired, it only fires again when the element leaves the view and comes back, or when it
 * has moved (the list above it grew).
 */
export function useLoadMoreOnView(onReach, enabled) {
  const ref = useRef(null)
  const callbackRef = useRef(onReach)
  const firedAtRef = useRef(null)
  useEffect(() => { callbackRef.current = onReach })

  useEffect(() => {
    const node = ref.current
    if (!enabled || !node || typeof IntersectionObserver === 'undefined') return undefined
    const observer = new IntersectionObserver((entries) => {
      if (!entries.some((entry) => entry.isIntersecting)) {
        firedAtRef.current = null
        return
      }
      const position = node.offsetTop
      if (firedAtRef.current === position) return
      firedAtRef.current = position
      callbackRef.current()
    }, { rootMargin: '400px' })
    observer.observe(node)
    return () => observer.disconnect()
  }, [enabled])

  return ref
}
