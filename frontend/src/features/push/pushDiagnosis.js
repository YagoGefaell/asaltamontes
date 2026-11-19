// T49c2: Ajustes → Notificaciones → «Comprobar los avisos». Looks at every link of the chain (browser, installed app,
// permission, subscription, service worker, server) and says, in plain words, the first one that breaks it.
import { detectPlatform, isStandalone } from '../pwa/platform.js'
import { getWebPushConfigRequest } from './push.service.js'
import { currentSubscription, pushWorkerState } from './webPush.js'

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
    return { code: 'install', text: 'Instala la app en la pantalla de inicio: en iPhone los avisos solo llegan así. Ábrela en Safari, pulsa Compartir y «Añadir a pantalla de inicio».' }
  }
  if (!supported) return { code: 'unsupported', text: 'Este navegador no puede recibir avisos fuera de la app.' }
  if (server === 'off') return { code: 'server-off', text: 'El servidor no tiene los avisos configurados. Avisa a quien administra la app.' }
  if (permission === 'denied') {
    return {
      code: 'denied',
      text: ios
        ? 'Permiso bloqueado en Ajustes de iOS. Ve a Ajustes → Notificaciones → Asaltamontes y permite las notificaciones.'
        : 'Permiso bloqueado. Permite las notificaciones para esta app en los ajustes del navegador o del sistema.',
    }
  }
  if (permission !== 'granted' || !subscribed) return { code: 'off', text: 'Los avisos no están activados en este dispositivo.' }
  if (worker !== 'ok') {
    return { code: 'worker', text: 'La app tiene que actualizarse para mostrar avisos. Pulsa «Activar de nuevo» para terminar de instalarla.' }
  }
  if (registered === false) {
    return { code: 'not-registered', text: 'El servidor ya no tiene registrado este dispositivo, así que no le envía avisos.' }
  }
  if (server === 'unknown') return { code: 'server-unknown', text: 'No hemos podido hablar con el servidor. Comprueba tu conexión.' }
  return { code: 'ok', text: 'Todo está en orden en este dispositivo. Si aun así no te llegan, envía un aviso de prueba.' }
}
