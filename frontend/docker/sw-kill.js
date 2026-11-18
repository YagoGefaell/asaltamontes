// T47a: kill switch at runtime (PWA_KILL_SWITCH=true). The entrypoint serves this file as /sw.js.
// Same behaviour as the self-destroying worker of vite-plugin-pwa: clears every cache and unregisters itself.
self.addEventListener('install', () => self.skipWaiting())
self.addEventListener('activate', (event) => {
  event.waitUntil(
    caches.keys()
      .then((keys) => Promise.all(keys.map((key) => caches.delete(key))))
      .then(() => self.registration.unregister())
      .then(() => self.clients.matchAll({ type: 'window' }))
      .then((clients) => clients.forEach((client) => client.navigate(client.url))),
  )
})
