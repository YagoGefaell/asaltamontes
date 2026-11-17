// T47a: configuración pública del frontend que se decide al ARRANCAR el contenedor, no al compilar.
// nginx genera /config.js (frontend/docker/40-runtime-config.sh) con `window.__APP_CONFIG__ = {...}`.
// Regla: un valor de runtime no vacío manda; si falta (npm run dev, el /config.js vacío de public/, imágenes
// construidas con los build args de siempre) se usa el valor de compilación (`import.meta.env.VITE_*`).

const isTrue = (value) => value === true || value === 'true'

export function readRuntimeConfig(win = globalThis.window, env = import.meta.env) {
  const runtime = win?.__APP_CONFIG__ ?? {}
  const googleClientId = (typeof runtime.googleClientId === 'string' && runtime.googleClientId.trim())
    || env?.VITE_GOOGLE_CLIENT_ID
    || ''
  const killSwitch = isTrue(runtime.pwaKillSwitch) || isTrue(env?.VITE_PWA_KILL_SWITCH)
  // Como en pwa.config.js: el kill switch gana a «desactivada»
  const disabled = !killSwitch && (isTrue(runtime.pwaDisabled) || isTrue(env?.VITE_PWA_DISABLED))
  return { googleClientId, pwaDisabled: disabled, pwaKillSwitch: killSwitch }
}
