// T42c (D-040): Web Push en el service worker. Lo carga sw.js con importScripts (ver pwa.config.js); no se precachea
// y nginx lo sirve siempre revalidado. Mantiene los principios de T26b: aquí no hay caché ni manejo de peticiones.
//
// Payload (cifrado por el servidor, T42b): { title, body, url, tag, kind, type, badge, actions? }. `url` es una ruta de la app.
// T80c: `actions` = [{ action, title, url }], botones del aviso (no existen en Safari de iPhone: ahí solo cuenta `url`).
(function () {
  var FALLBACK_PATH = '/home'
  var NAVIGATE_MESSAGE = 'asaltamontes:navigate'
  // T49c2: the page asks whether the active worker can show a push (a worker built before T42c has no handler)
  var PING_MESSAGE = 'asaltamontes:push-sw-ping'
  // Bump it when the page needs a newer push-sw.js (webPush.js PUSH_SW_VERSION)
  var VERSION = 1
  var SUBSCRIPTION_CHANGED_MESSAGE = 'asaltamontes:subscription-changed'
  // Rutas del servidor: no son pantallas de la app, nunca se abren desde un aviso
  var NOT_APP_PATH = /^\/(api|auth|actuator|media|ws-asaltamontes)(\/|\?|#|$)/
  // T80c: los botones que la app sabe hacer. «Esta semana no puedo» la saca de esa quedada al abrirla: la página pregunta
  // aquí si su ruta la acaba de abrir ese botón (un enlace con ?week=skip pegado en otro sitio no la tiene). Solo en
  // memoria y de un solo uso: si el worker se para antes, la página solo destaca el botón
  var KNOWN_ACTIONS = ['skip-week']
  var ACTION_MESSAGE = 'asaltamontes:push-action'
  var ACTION_MAX_AGE_MS = 2 * 60 * 1000
  var lastAction = null

  // Solo rutas del propio origen: empieza por «/» (no «//» ni «/\»), sin caracteres de control y sin salir de él.
  function safeAppPath(value) {
    if (typeof value !== 'string' || value.charAt(0) !== '/') return FALLBACK_PATH
    // eslint-disable-next-line no-control-regex
    if (value.charAt(1) === '/' || value.charAt(1) === '\\' || /[\u0000-\u001f\u007f]/.test(value)) return FALLBACK_PATH
    try {
      var parsed = new URL(value, self.location.origin)
      if (parsed.origin !== self.location.origin) return FALLBACK_PATH
      var path = parsed.pathname + parsed.search + parsed.hash
      return NOT_APP_PATH.test(path) ? FALLBACK_PATH : path
    } catch {
      return FALLBACK_PATH
    }
  }

  function text(value, max) {
    return typeof value === 'string' ? value.slice(0, max) : ''
  }

  function readPayload(event) {
    try {
      var data = event.data ? event.data.json() : null
      return data && typeof data === 'object' ? data : {}
    } catch {
      return {}
    }
  }

  // Solo los botones conocidos, con su ruta de la app; sin soporte de botones, ninguno
  function readActions(value) {
    var max = self.Notification && self.Notification.maxActions
    if (!Array.isArray(value) || !(max > 0)) return []
    return value
      .filter(function (a) { return a && KNOWN_ACTIONS.indexOf(a.action) !== -1 && text(a.title, 40) })
      .slice(0, max)
      .map(function (a) { return { action: a.action, title: text(a.title, 40), url: safeAppPath(a.url) } })
  }

  // Siempre se muestra algo: Safari revoca la suscripción si llega un push sin aviso visible
  self.addEventListener('push', function (event) {
    var data = readPayload(event)
    var tag = text(data.tag, 100)
    var actions = readActions(data.actions)
    var options = {
      body: text(data.body, 300),
      icon: '/icon-192.png',
      data: { url: safeAppPath(data.url) },
    }
    if (actions.length) {
      options.actions = actions.map(function (a) { return { action: a.action, title: a.title } })
      options.data.actions = {}
      actions.forEach(function (a) { options.data.actions[a.action] = a.url })
    }
    // Mismo `tag`: el aviso nuevo sustituye al anterior de esa conversación en vez de apilarse, y vuelve a sonar
    if (tag) {
      options.tag = tag
      options.renotify = true
    }
    var work = [self.registration.showNotification(text(data.title, 100) || 'Asaltamontes', options)]
    var badge = updateBadge(data.badge)
    if (badge) work.push(badge)
    event.waitUntil(Promise.all(work))
  })

  // T49b (D-046): `badge` is her total of pending items. Without the Badging API, or without a number, nothing happens
  function updateBadge(value) {
    try {
      var nav = self.navigator
      if (!nav || typeof value !== 'number' || !isFinite(value) || value < 0) return null
      var count = Math.floor(value)
      var result = count > 0
        ? (nav.setAppBadge && nav.setAppBadge(count))
        : (nav.clearAppBadge ? nav.clearAppBadge() : nav.setAppBadge && nav.setAppBadge(0))
      // The badge never stops the notification from showing
      return result && result.catch ? result.catch(function () {}) : null
    } catch {
      return null
    }
  }

  async function openApp(path) {
    var windows = await self.clients.matchAll({ type: 'window', includeUncontrolled: true })
    var ours = windows.filter(function (client) { return client.url.indexOf(self.location.origin + '/') === 0 })
    var client = ours.find(function (c) { return c.focused }) || ours[0]
    if (client) {
      try { await client.focus() } catch { /* sin permiso para enfocar: se navega igualmente */ }
      // La app navega con su router (sin recargar); si la ventana no estuviera escuchando, queda enfocada
      client.postMessage({ type: NAVIGATE_MESSAGE, url: path })
      return undefined
    }
    return self.clients.openWindow(path)
  }

  // Se anota antes de abrir: la página lo pregunta (y lo gasta) al cargar esa ruta
  function openAction(action, path) {
    lastAction = { path: path, at: Date.now() }
    return openApp(path)
  }

  function takeAction(path) {
    var match = lastAction && lastAction.path === path && Date.now() - lastAction.at < ACTION_MAX_AGE_MS
    if (match) lastAction = null
    return Boolean(match)
  }

  self.addEventListener('notificationclick', function (event) {
    event.notification.close()
    var data = event.notification.data
    var actionUrl = event.action && data && data.actions && data.actions[event.action]
    if (actionUrl && KNOWN_ACTIONS.indexOf(event.action) !== -1) {
      event.waitUntil(openAction(event.action, safeAppPath(actionUrl)))
      return
    }
    event.waitUntil(openApp(safeAppPath(data && data.url)))
  })

  // T49c2: answers on the port the page sent, never to anyone else. Says nothing about the user or the subscription
  self.addEventListener('message', function (event) {
    var data = event.data
    var port = event.ports && event.ports[0]
    if (!data || !port) return
    if (data.type === PING_MESSAGE) port.postMessage({ type: PING_MESSAGE, version: VERSION })
    // T80c: only answers whether this path was just opened by a button; nothing else
    if (data.type === ACTION_MESSAGE) port.postMessage({ type: ACTION_MESSAGE, used: takeAction(safeAppPath(data.path)) })
  })

  // The browser or the push service replaced the subscription (expiry, key change). Subscribes again with the same
  // server key if the browser did not, and tells the open windows so the app registers it with the server (it needs
  // the session, which only the page has). Without a window, the next start of the app registers it (PushBridge).
  async function resubscribe(event) {
    if (event.newSubscription) return event.newSubscription
    var old = event.oldSubscription
    var key = old && old.options && old.options.applicationServerKey
    if (!key) return null
    try {
      return await self.registration.pushManager.subscribe({ userVisibleOnly: true, applicationServerKey: key })
    } catch {
      return null
    }
  }

  async function onSubscriptionChange(event) {
    await resubscribe(event)
    var windows = await self.clients.matchAll({ type: 'window', includeUncontrolled: true })
    windows
      .filter(function (client) { return client.url.indexOf(self.location.origin + '/') === 0 })
      .forEach(function (client) { client.postMessage({ type: SUBSCRIPTION_CHANGED_MESSAGE }) })
  }

  self.addEventListener('pushsubscriptionchange', function (event) {
    event.waitUntil(onSubscriptionChange(event))
  })
})()
