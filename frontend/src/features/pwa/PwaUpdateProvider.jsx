import { useCallback, useEffect, useMemo, useRef, useState } from 'react'
import { registerSW } from 'virtual:pwa-register'

import { readRuntimeConfig } from '../../config/runtimeConfig.js'
import { PwaUpdateContext, UPDATE_CHECK_MS } from './pwaUpdateContext.js'
import { whenReloadAllowed } from './reloadGate.js'

function watchForUpdates(registration, onChecked) {
  if (!registration) return
  const check = () => {
    if (navigator.onLine) registration.update().then(onChecked, () => {})
  }
  setInterval(check, UPDATE_CHECK_MS)
  document.addEventListener('visibilitychange', () => {
    if (document.visibilityState === 'visible') check()
  })
}

// `update()` solo descarga el sw.js: el SW nuevo se instala después. Esperamos a que termine para saber si hay versión nueva.
function settled(worker) {
  return new Promise((resolve) => {
    const done = () => ['installed', 'activated', 'redundant'].includes(worker.state)
    if (!worker || done()) return resolve()
    worker.addEventListener('statechange', () => done() && resolve())
  })
}

/**
 * T26b / BUG-106: un único `registerSW` para toda la app. Separa «hay una versión nueva en espera» (`needRefresh`,
 * dura hasta recargar) de «la franja se ha ocultado» (`noticeDismissed`), para que Ajustes pueda seguir ofreciendo
 * actualizar después de «Más tarde». No recarga sola.
 */
export function PwaUpdateProvider({ children }) {
  const [needRefresh, setNeedRefresh] = useState(false)
  const [noticeDismissed, setNoticeDismissed] = useState(false)
  // 'idle' | 'checking' | 'upToDate' | 'offline'
  const [checkState, setCheckState] = useState('idle')
  const [lastCheckedAt, setLastCheckedAt] = useState(null)
  const updateSW = useRef(null)
  const registration = useRef(null)

  useEffect(() => {
    // PWA_DISABLED en runtime (T47a): no se registra. El kill switch sí, para que el navegador recoja su sw.js
    if (readRuntimeConfig().pwaDisabled) return
    updateSW.current = registerSW({
      onNeedRefresh: () => setNeedRefresh(true),
      // T49c2: same reload as the default one, but never in the middle of turning the notifications on
      onNeedReload: () => whenReloadAllowed().then(() => window.location.reload()),
      onRegisteredSW: (_url, reg) => {
        registration.current = reg
        watchForUpdates(reg, () => setLastCheckedAt(new Date()))
      },
    })
  }, [])

  const update = useCallback(() => {
    setNeedRefresh(false)
    return updateSW.current?.(true)
  }, [])
  const dismiss = useCallback(() => setNoticeDismissed(true), [])

  const checkForUpdates = useCallback(async () => {
    if (!navigator.onLine) return setCheckState('offline')
    setCheckState('checking')
    try {
      const reg = registration.current
      await reg?.update()
      if (reg?.installing) await settled(reg.installing)
      if (reg?.waiting) setNeedRefresh(true)
      setLastCheckedAt(new Date())
      setCheckState('upToDate')
    } catch {
      setCheckState('idle')
    }
  }, [])

  const value = useMemo(
    () => ({ needRefresh, noticeVisible: needRefresh && !noticeDismissed, checkState, lastCheckedAt, update, dismiss, checkForUpdates }),
    [needRefresh, noticeDismissed, checkState, lastCheckedAt, update, dismiss, checkForUpdates],
  )
  return <PwaUpdateContext.Provider value={value}>{children}</PwaUpdateContext.Provider>
}
