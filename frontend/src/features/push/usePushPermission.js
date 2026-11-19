import { useCallback, useEffect, useState } from 'react'
import { useAuth } from '../auth/hooks/useAuth'
import { getWebPushConfigRequest } from './push.service.js'
import { currentSubscription, disablePush, enablePush, getPushSupport, PushWorkerError } from './webPush.js'

/**
 * Estado de las notificaciones en este dispositivo (T42c):
 * `loading`, `unsupported` (navegador o servidor sin Web Push), `ios-install` (hay que instalar la app primero),
 * `denied`, `ask` (se puede pedir el permiso o, si ya estaba concedido, solo suscribirse) y `on`.
 */
export function usePushPermission() {
  const { isAuthenticated } = useAuth()
  const [status, setStatus] = useState('loading')
  const [publicKey, setPublicKey] = useState(null)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  // Bumped to look at the device again (Ajustes removes this browser's device from the list)
  const [checks, setChecks] = useState(0)

  useEffect(() => {
    if (!isAuthenticated) return undefined
    let cancelled = false
    const settle = (next) => { if (!cancelled) setStatus(next) }

    async function detect() {
      const support = getPushSupport()
      if (support === 'ios-install' || support === 'unsupported' || support === 'denied') return settle(support)
      try {
        const config = await getWebPushConfigRequest()
        if (!config.enabled) return settle('unsupported')
        if (!cancelled) setPublicKey(config.publicKey)
        return settle(support === 'granted' && (await currentSubscription()) ? 'on' : 'ask')
      } catch {
        return settle('unsupported')
      }
    }
    detect()
    return () => { cancelled = true }
  }, [isAuthenticated, checks])

  const enable = useCallback(async () => {
    if (!publicKey || busy) return
    setBusy(true)
    setError('')
    try {
      const result = await enablePush(publicKey)
      if (result === 'on') setStatus('on')
      else if (result === 'denied') setStatus('denied')
    } catch (err) {
      setError(err instanceof PushWorkerError ? err.message : 'No hemos podido activar las notificaciones. Inténtalo de nuevo.')
    } finally {
      setBusy(false)
    }
  }, [publicKey, busy])

  /** Ajustes (T42d): stops the notifications on this device. The browser permission stays, so enabling is one tap. */
  const disable = useCallback(async () => {
    if (busy) return
    setBusy(true)
    setError('')
    try {
      await disablePush()
      setStatus('ask')
    } catch {
      setError('No hemos podido desactivar las notificaciones. Inténtalo de nuevo.')
    } finally {
      setBusy(false)
    }
  }, [busy])

  const recheck = useCallback(() => setChecks((n) => n + 1), [])

  return { status, busy, error, enable, disable, recheck }
}
