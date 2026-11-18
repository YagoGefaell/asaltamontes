// T42c (D-040): Web Push en el service worker. Lo carga sw.js con importScripts (ver pwa.config.js); no se precachea
// y nginx lo sirve siempre revalidado. Mantiene los principios de T26b: aquí no hay caché ni manejo de peticiones.
//
// Payload (cifrado por el servidor, T42b): { title, body, url, tag, kind, type, badge }. `url` es una ruta de la app.
(function () {
  var FALLBACK_PATH = '/home'
  var NAVIGATE_MESSAGE = 'asaltamontes:navigate'
  // Rutas del servidor: no son pantallas de la app, nunca se abren desde un aviso
  var NOT_APP_PATH = /^\/(api|auth|actuator|media|ws-asaltamontes)(\/|\?|#|$)/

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

  // Siempre se muestra algo: Safari revoca la suscripción si llega un push sin aviso visible
  self.addEventListener('push', function (event) {
    var data = readPayload(event)
    var tag = text(data.tag, 100)
    var options = {
      body: text(data.body, 300),
      icon: '/icon-192.png',
      data: { url: safeAppPath(data.url) },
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

  self.addEventListener('notificationclick', function (event) {
    event.notification.close()
    var data = event.notification.data
    event.waitUntil(openApp(safeAppPath(data && data.url)))
  })
})()
