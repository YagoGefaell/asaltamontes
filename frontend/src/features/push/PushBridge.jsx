import { useEffect, useRef } from 'react'
import { useNavigate } from 'react-router-dom'
import { useAuth } from '../auth/hooks/useAuth'
import { isSafeAppPath, renewPushDevice, renewPushDeviceWithRetry, SUBSCRIPTION_CHANGED_MESSAGE } from './webPush.js'
import { useAppBadge } from './useAppBadge.js'
import { useReadNoticesCleanup } from './useReadNoticesCleanup.js'

// Message that public/push-sw.js sends to an open window when a notification is tapped
const NAVIGATE_MESSAGE = 'asaltamontes:navigate'

/**
 * T42c, nothing to see: with a session it renews this device's subscription at startup, and it takes the user to
 * the screen of a notification tapped while the app was open (the service worker focuses the window and asks for it).
 */
export default function PushBridge() {
  const { isAuthenticated } = useAuth()
  const navigate = useNavigate()
  useAppBadge(isAuthenticated)
  useReadNoticesCleanup(isAuthenticated)
  // Read by the renewal retries, which outlive the render that started them
  const signedIn = useRef(isAuthenticated)
  useEffect(() => {
    signedIn.current = isAuthenticated
  }, [isAuthenticated])

  useEffect(() => {
    if (!isAuthenticated) return
    renewPushDevice().catch(() => {})
  }, [isAuthenticated])

  useEffect(() => {
    const worker = navigator.serviceWorker
    if (!worker?.addEventListener) return undefined
    const onMessage = (event) => {
      const { type, url } = event.data ?? {}
      // The service worker already checked it; whoever else could post here is checked again
      if (type === NAVIGATE_MESSAGE && isSafeAppPath(url)) navigate(url)
      // T49c2: the browser replaced the subscription; only with a session (renewing never subscribes by itself)
      if (type === SUBSCRIPTION_CHANGED_MESSAGE && signedIn.current) {
        renewPushDeviceWithRetry(window, undefined, { stillSignedIn: () => signedIn.current }).catch(() => {})
      }
    }
    worker.addEventListener('message', onMessage)
    return () => worker.removeEventListener('message', onMessage)
  }, [navigate])

  return null
}
