// T26b: service worker prudente. Solo precache del shell estático; NUNCA caché de respuestas (sin runtimeCaching).
// Las peticiones a la API, auth, WebSocket, actuator y media (URLs firmadas de fotos, T23d1) van a la red tal cual.
// El manifest sigue siendo el estático de public/ (T26a).

// Rutas que el service worker no debe tocar ni siquiera como navegación (fallback al index.html).
// T60a: /q/ is the page of a shared link, written by the backend (Open Graph), not the SPA
export const NEVER_CACHED = [/^\/api\//, /^\/auth\//, /^\/ws-asaltamontes/, /^\/actuator\//, /^\/media\//, /^\/q\//]

export function pwaOptions(env = {}) {
  return {
    // VITE_PWA_DISABLED=true: la build no emite sw.js ni registra nada. El kill switch tiene prioridad:
    // con ambos a true se emite el sw.js autodestructivo (si no, los dispositivos conservarían el worker)
    disable: env.VITE_PWA_DISABLED === 'true' && env.VITE_PWA_KILL_SWITCH !== 'true',
    // VITE_PWA_KILL_SWITCH=true: emite un sw.js que se desregistra y borra sus cachés (ver README)
    selfDestroying: env.VITE_PWA_KILL_SWITCH === 'true',
    strategies: 'generateSW',
    registerType: 'prompt',
    injectRegister: false,
    manifest: false,
    includeAssets: [],
    workbox: {
      globPatterns: ['**/*.{js,css,html,svg,png,woff2}'],
      // T42c: manejadores `push` y `notificationclick` (public/push-sw.js). Sin caché: solo avisos
      importScripts: ['push-sw.js'],
      // push-sw.js: se sirve siempre revalidado (nginx) y el navegador lo vigila al buscar un sw.js nuevo.
      // config.js (T47a): lo genera nginx al arrancar y cambia sin recompilar: el worker nunca debe cachearlo.
      // sentry-*.js (T27c): the SDK is downloaded only when there is a DSN; precaching it would make every device fetch it.
      globIgnores: ['push-sw.js', 'config.js', 'assets/sentry-*.js'],
      navigateFallback: '/index.html',
      navigateFallbackDenylist: NEVER_CACHED,
      cleanupOutdatedCaches: true,
      // Sin skipWaiting/clientsClaim automáticos: la usuaria decide cuándo actualizar (no se pierde lo que escribe)
    },
  }
}
