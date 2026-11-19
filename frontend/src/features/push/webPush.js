// T42c (D-040): Web Push en la PWA. Soporte del navegador, suscripción con la clave VAPID del servidor y alta o baja del
// dispositivo. Cada función recibe `win` para poder probarla sin navegador.
import { detectPlatform, isStandalone } from '../pwa/platform.js'
import { storage } from '../../utils/helpers.js'
import { holdReload } from '../pwa/reloadGate.js'
import {
  getWebPushConfigRequest,
  registerPushDeviceRequest,
  removePushDeviceRequest,
  unregisterPushDeviceRequest,
} from './push.service.js'

// The id the server gave this browser's device: Ajustes (T42d) marks it in the list and, when she removes it, also
// drops the browser subscription. The server never says which of her devices is the one asking.
export const PUSH_DEVICE_ID_KEY = 'asaltamontes.pushDeviceId'
export const thisPushDeviceId = () => storage.get(PUSH_DEVICE_ID_KEY, null)

const READY_TIMEOUT_MS = 5000
// T49c2: how long a worker has to answer the ping, and to install or activate
const PING_TIMEOUT_MS = 2000
const ACTIVATE_TIMEOUT_MS = 10000
const PING_MESSAGE = 'asaltamontes:push-sw-ping'
// What public/push-sw.js sends when the browser replaced the subscription (T49c2)
export const SUBSCRIPTION_CHANGED_MESSAGE = 'asaltamontes:subscription-changed'
const RENEW_RETRY_DELAYS_MS = [2000, 8000]
const UNREGISTER_TIMEOUT_MS = 3000
// Rutas del servidor: no son pantallas de la app (igual que en public/push-sw.js)
const NOT_APP_PATH = /^\/(api|auth|actuator|media|ws-asaltamontes)(\/|\?|#|$)/

/**
 * Qué puede hacer este dispositivo con los avisos:
 * `ios-install` (iPhone/iPad: solo con la app añadida a la pantalla de inicio), `unsupported`, `denied` (permiso
 * bloqueado: solo se desbloquea en el navegador), `default` (aún no se ha preguntado) o `granted`.
 */
export function getPushSupport(win = window) {
  const platform = detectPlatform(win.navigator)
  if (platform.startsWith('ios') && !isStandalone(win)) return 'ios-install'
  if (!('serviceWorker' in win.navigator) || !('PushManager' in win) || !('Notification' in win)) return 'unsupported'
  return win.Notification.permission === 'denied' ? 'denied' : win.Notification.permission === 'granted' ? 'granted' : 'default'
}

/** Ruta de la propia app: empieza por «/» (no «//» ni «/\»), sin caracteres de control y sin salir del origen. */
export function isSafeAppPath(value, origin = window.location.origin) {
  if (typeof value !== 'string' || value[0] !== '/' || value[1] === '/' || value[1] === '\\') return false
  // eslint-disable-next-line no-control-regex
  if (/[\u0000-\u001f\u007f]/.test(value)) return false
  try {
    const parsed = new URL(value, origin)
    return parsed.origin === origin && !NOT_APP_PATH.test(parsed.pathname + parsed.search + parsed.hash)
  } catch {
    return false
  }
}

/** «Chrome en Android»: para que la usuaria reconozca el dispositivo en la lista de Ajustes (T42d). */
export function deviceLabel(userAgent = navigator.userAgent) {
  const ua = userAgent || ''
  let browser = 'Navegador'
  if (/Edg(A|iOS)?\//.test(ua)) browser = 'Edge'
  else if (/SamsungBrowser/.test(ua)) browser = 'Samsung Internet'
  else if (/Firefox|FxiOS/.test(ua)) browser = 'Firefox'
  else if (/OPR\/|OPT\//.test(ua)) browser = 'Opera'
  else if (/Chrome|CriOS/.test(ua)) browser = 'Chrome'
  else if (/Safari/.test(ua)) browser = 'Safari'
  let os = ''
  if (/iPhone/.test(ua)) os = 'iPhone'
  else if (/iPad/.test(ua)) os = 'iPad'
  else if (/Android/.test(ua)) os = 'Android'
  else if (/Windows/.test(ua)) os = 'Windows'
  else if (/Macintosh|Mac OS X/.test(ua)) os = 'Mac'
  else if (/Linux|X11/.test(ua)) os = 'Linux'
  return os ? `${browser} en ${os}` : browser
}

export function urlBase64ToBytes(value) {
  const padded = value.replace(/-/g, '+').replace(/_/g, '/').padEnd(Math.ceil(value.length / 4) * 4, '=')
  return Uint8Array.from(atob(padded), (c) => c.charCodeAt(0))
}

const sameBytes = (a, b) => Boolean(a && b) && a.byteLength === b.byteLength && new Uint8Array(a).every((v, i) => v === b[i])

/** The registration of the service worker, if there is one (without waiting for it). */
async function existingRegistration(nav) {
  return (await nav.serviceWorker?.getRegistration?.()) ?? null
}

/** The registration with an active worker (a subscription needs one); `null` if it does not come up in time. */
async function activeRegistration(nav) {
  return Promise.race([nav.serviceWorker.ready, new Promise((resolve) => setTimeout(() => resolve(null), READY_TIMEOUT_MS))])
}

/**
 * T49c2: asks a service worker whether it can show a push. Resolves to the version of its push-sw.js, or `null` when
 * it does not answer: a worker built before T42c has no push handler, so a push that reaches it shows nothing (and
 * Safari then drops the subscription).
 */
export function pingWorker(worker, timeout = PING_TIMEOUT_MS) {
  if (!worker?.postMessage || typeof MessageChannel === 'undefined') return Promise.resolve(null)
  return new Promise((resolve) => {
    const channel = new MessageChannel()
    const finish = (value) => {
      clearTimeout(timer)
      channel.port1.onmessage = null
      channel.port1.close()
      resolve(value)
    }
    const timer = setTimeout(() => finish(null), timeout)
    channel.port1.onmessage = (event) => {
      const { type, version } = event.data ?? {}
      finish(type === PING_MESSAGE && Number.isInteger(version) ? version : null)
    }
    try {
      worker.postMessage({ type: PING_MESSAGE }, [channel.port2])
    } catch {
      finish(null)
    }
  })
}

/** Waits until the worker reaches one of `states`; `false` if it does not in time. */
function untilState(worker, states, timeout = ACTIVATE_TIMEOUT_MS) {
  return new Promise((resolve) => {
    if (states.includes(worker.state)) return resolve(true)
    const onChange = () => {
      if (!states.includes(worker.state)) return
      clearTimeout(timer)
      worker.removeEventListener('statechange', onChange)
      resolve(true)
    }
    const timer = setTimeout(() => {
      worker.removeEventListener('statechange', onChange)
      resolve(false)
    }, timeout)
    worker.addEventListener('statechange', onChange)
  })
}

/** The active service worker cannot show a push and there is no newer one to take over. */
export class PushWorkerError extends Error {
  constructor() {
    super('La app tiene que actualizarse para poder mostrar avisos. Ciérrala del todo, vuelve a abrirla y prueba otra vez.')
    this.name = 'PushWorkerError'
  }
}

/**
 * Who receives the pushes in this browser: `ok` (the active worker has the push handler), `waiting` (it has not, and a
 * newer one waits to take over), `outdated` (it has not and there is nothing newer) or `none` (no service worker).
 */
export async function pushWorkerState(nav = navigator) {
  let registration = null
  try {
    registration = await existingRegistration(nav)
  } catch {
    return 'none'
  }
  if (!registration?.active) return 'none'
  if ((await pingWorker(registration.active)) !== null) return 'ok'
  return registration.waiting ? 'waiting' : 'outdated'
}

/**
 * T49c2 (hypothesis A2): with `registerType: 'prompt'` a new sw.js waits until she taps «Actualizar», and the push goes
 * to the active worker. If that one cannot show it, the newer one takes over before subscribing. The reload that
 * follows a new worker (PwaUpdateProvider) waits until the subscription is done.
 */
async function ensurePushWorker(registration) {
  if ((await pingWorker(registration.active)) !== null) return
  await Promise.resolve(registration.update?.()).catch(() => {})
  if (registration.installing) await untilState(registration.installing, ['installed', 'activated', 'redundant'])
  const next = registration.waiting
  if (!next) throw new PushWorkerError()
  // The message the workbox worker listens to (vite-plugin-pwa, prompt mode)
  next.postMessage({ type: 'SKIP_WAITING' })
  await untilState(next, ['activated', 'redundant'])
  if ((await pingWorker(registration.active)) === null) throw new PushWorkerError()
}

/** The subscription this browser already has, or `null`. */
export async function currentSubscription(nav = navigator) {
  try {
    const registration = await existingRegistration(nav)
    return (await registration?.pushManager?.getSubscription()) ?? null
  } catch {
    return null
  }
}

function toDevice(subscription, nav) {
  const { endpoint, keys } = subscription.toJSON()
  return { endpoint, p256dh: keys?.p256dh, auth: keys?.auth, label: deviceLabel(nav.userAgent) }
}

/**
 * Subscribes with the server key (or reuses a subscription made with it) and registers the device. With
 * `ensureWorker`, first makes sure the worker that will receive the pushes can show them. Without `allowSubscribe`
 * (renewing) it never creates a subscription that is not there: a logout may have just removed it, and making one would
 * send her notices to a device she left. The one exception is a subscription it drops itself because of a rotated key.
 * Resolves to the subscription, or `null` when there was none to renew.
 */
async function subscribeAndRegister(publicKey, nav, { ensureWorker = false, allowSubscribe = false } = {}) {
  const registration = await activeRegistration(nav)
  if (!registration) throw new Error('El service worker no está listo')
  if (ensureWorker) await ensurePushWorker(registration)
  const key = urlBase64ToBytes(publicKey)
  let subscription = await registration.pushManager.getSubscription()
  if (!subscription && !allowSubscribe) return null
  // Made with another key (the server rotated its VAPID pair): the push service would refuse every send
  if (subscription && !sameBytes(subscription.options?.applicationServerKey, key)) {
    await subscription.unsubscribe()
    subscription = null
  }
  subscription ??= await registration.pushManager.subscribe({ userVisibleOnly: true, applicationServerKey: key })
  const device = await registerPushDeviceRequest(toDevice(subscription, nav))
  if (device?.publicId) storage.set(PUSH_DEVICE_ID_KEY, device.publicId)
  return subscription
}

/**
 * «Activar avisos». Must run from a tap: the permission prompt is the first thing it does. Resolves to
 * `'on'`, `'denied'` (she said no or the browser blocks it) or `'dismissed'` (closed the prompt without answering).
 */
export async function enablePush(publicKey, win = window) {
  const permission = await win.Notification.requestPermission()
  if (permission === 'denied') return 'denied'
  if (permission !== 'granted') return 'dismissed'
  await holdReload(() => subscribeAndRegister(publicKey, win.navigator, { ensureWorker: true, allowSubscribe: true }))
  return 'on'
}

/**
 * On startup: a device that already has a subscription tells the server it is still there (and picks up a rotated
 * key). Never asks for permission and never subscribes by itself: after a logout the subscription is gone, so the next
 * person to log in on a shared device gets no push she did not ask for.
 */
export async function renewPushDevice(win = window) {
  if (getPushSupport(win) !== 'granted' || !(await currentSubscription(win.navigator))) return false
  const config = await getWebPushConfigRequest()
  if (!config.enabled) return false
  return Boolean(await subscribeAndRegister(config.publicKey, win.navigator))
}

/**
 * T49c2: the service worker says the browser replaced the subscription. Registers the new one, trying again a couple of
 * times (the network may be coming back, e.g. right after the phone wakes up), while `stillSignedIn()` says so.
 */
export async function renewPushDeviceWithRetry(win = window, delays = RENEW_RETRY_DELAYS_MS, { stillSignedIn = () => true } = {}) {
  for (let attempt = 0; ; attempt += 1) {
    // She may have logged out while waiting: never renew for a session that is gone
    if (!stillSignedIn()) return false
    try {
      return await renewPushDevice(win)
    } catch (error) {
      if (attempt >= delays.length) throw error
      await new Promise((resolve) => setTimeout(resolve, delays[attempt]))
    }
  }
}

/** Closes the notices still in the tray: after a logout they would show the previous user's messages. */
async function closeShownNotifications(nav) {
  try {
    const registration = await existingRegistration(nav)
    const notices = (await registration?.getNotifications?.()) ?? []
    notices.forEach((notice) => notice.close())
  } catch {
    // Best effort
  }
}

/** Leaves this browser without a subscription (the push service then refuses it, whatever the server still keeps). */
export async function dropLocalSubscription(nav = navigator) {
  storage.remove(PUSH_DEVICE_ID_KEY)
  const subscription = await currentSubscription(nav)
  await subscription?.unsubscribe().catch(() => {})
  await closeShownNotifications(nav)
  return subscription
}

/**
 * Ajustes → «Desactivar en este dispositivo» (T42d): the server first (if it fails, nothing changes and she can try
 * again), then the browser. The permission stays granted, so she can turn them on again with a tap.
 */
export async function disablePush(nav = navigator) {
  const subscription = await currentSubscription(nav)
  if (subscription) await unregisterPushDeviceRequest(subscription.endpoint)
  await dropLocalSubscription(nav)
}

/** Ajustes → «Quitar» on a device of the list. If it is this browser's, its subscription goes too. */
export async function removePushDevice(publicId, nav = navigator) {
  await removePushDeviceRequest(publicId)
  if (publicId === thisPushDeviceId()) await dropLocalSubscription(nav)
}

/**
 * Before logging out: removes this device from the server (it needs the session, so it comes first) and from the
 * browser. Never throws: closing the session must not depend on it.
 */
export async function unregisterThisDevice(nav = navigator) {
  try {
    const subscription = await currentSubscription(nav)
    if (!subscription) return
    try {
      // Logging out must not wait for a slow or missing network
      await Promise.race([
        unregisterPushDeviceRequest(subscription.endpoint),
        new Promise((resolve) => setTimeout(resolve, UNREGISTER_TIMEOUT_MS)),
      ])
    } finally {
      storage.remove(PUSH_DEVICE_ID_KEY)
      await subscription.unsubscribe().catch(() => {})
      await closeShownNotifications(nav)
    }
  } catch {
    // Offline or already expired: the server drops the device when the push service says it is gone
  }
}
