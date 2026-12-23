// T49c2: Ajustes → Notificaciones → «Comprobar los avisos». Looks at every link of the chain (browser, installed app,
// permission, subscription, service worker, server) and says, in plain words, the first one that breaks it.
import { detectPlatform, isStandalone } from '../pwa/platform.js'
import { getWebPushConfigRequest } from './push.service.js'
import { currentSubscription, pushWorkerState } from './webPush.js'
import i18n from '../../i18n/index.js'

const problemText = (key) => i18n.t(`settings.pushCheck.problems.${key}`)

/**
 * `{ ios, installed, supported, permission, subscribed, worker, server }`:
 * `permission` is `granted`, `denied`, `default` or `unsupported`; `worker` as `pushWorkerState`; `server` is `on`,
 * `off` (no VAPID keys) or `unknown` (it did not answer).
 */
export async function diagnosePush(win = window) {
  const nav = win.navigator
  const ios = detectPlatform(nav).startsWith('ios')
  const installed = isStandalone(win)
  const supported = Boolean(nav.serviceWorker) && 'PushManager' in win && 'Notification' in win
  let server = 'unknown'
  try {
    server = (await getWebPushConfigRequest()).enabled ? 'on' : 'off'
  } catch {
    // Stays unknown
  }
  if (!supported) return { ios, installed, supported, permission: 'unsupported', subscribed: false, worker: 'none', server }
  const [subscription, worker] = await Promise.all([currentSubscription(nav), pushWorkerState(nav)])
  return { ios, installed, supported, permission: win.Notification.permission, subscribed: Boolean(subscription), worker, server }
}

/**
 * The first problem of the chain, `{ code, text }`. `registered` says whether the server has this device (`null` if it
 * is not known). `code` is `ok` when nothing breaks it: then only a test notice can tell more.
 */
export function pushProblem(diagnosis, registered = null) {
  const { ios, installed, supported, permission, subscribed, worker, server } = diagnosis
  if (ios && !installed) {
    return { code: 'install', text: problemText('install') }
  }
  if (!supported) return { code: 'unsupported', text: problemText('unsupported') }
  if (server === 'off') return { code: 'server-off', text: problemText('serverOff') }
  if (permission === 'denied') {
    return {
      code: 'denied',
      text: ios
        ? problemText('deniedIos')
        : problemText('denied'),
    }
  }
  if (permission !== 'granted' || !subscribed) return { code: 'off', text: problemText('off') }
  if (worker !== 'ok') {
    return { code: 'worker', text: problemText('worker') }
  }
  if (registered === false) {
    return { code: 'not-registered', text: problemText('notRegistered') }
  }
  if (server === 'unknown') return { code: 'server-unknown', text: problemText('serverUnknown') }
  return { code: 'ok', text: problemText('ok') }
}
