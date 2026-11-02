import { useCallback, useEffect, useRef, useState } from 'react'
import { registerSW } from 'virtual:pwa-register'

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
    })
  }, [])

  const update = useCallback(() => {
    setNeedRefresh(false)
    return updateSW.current?.(true)
  }, [])
  const dismiss = useCallback(() => setNeedRefresh(false), [])

  return { needRefresh, update, dismiss }
}
