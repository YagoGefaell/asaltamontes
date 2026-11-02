import { useCallback, useEffect, useRef, useState } from 'react'
import { registerSW } from 'virtual:pwa-register'

// Cada cuánto se busca un sw.js nuevo en una pestaña abierta (y al volver a primer plano)
export const UPDATE_CHECK_MS = 60 * 60 * 1000

function watchForUpdates(registration) {
  if (!registration) return
  const check = () => {
    if (navigator.onLine) registration.update().catch(() => {})
  }
  setInterval(check, UPDATE_CHECK_MS)
  document.addEventListener('visibilitychange', () => {
    if (document.visibilityState === 'visible') check()
  })
}

/**
 * T26b: registra el service worker y avisa cuando hay una versión nueva. No recarga sola:
 * `update()` activa el SW nuevo y recarga; `dismiss()` lo deja para más tarde.
 */
export function usePwaUpdate() {
  const [needRefresh, setNeedRefresh] = useState(false)
  const updateSW = useRef(null)

  useEffect(() => {
    updateSW.current = registerSW({
      onNeedRefresh: () => setNeedRefresh(true),
      onRegisteredSW: (_url, registration) => watchForUpdates(registration),
    })
  }, [])

  const update = useCallback(() => {
    setNeedRefresh(false)
    return updateSW.current?.(true)
  }, [])
  const dismiss = useCallback(() => setNeedRefresh(false), [])

  return { needRefresh, update, dismiss }
}
