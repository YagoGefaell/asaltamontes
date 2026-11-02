// Detección de plataforma para la hoja «Instalar app» (T26c).
// iOS no tiene `beforeinstallprompt`: solo se puede instalar desde Safari con «Añadir a pantalla de inicio».

const IOS_OTHER_BROWSER = /CriOS|FxiOS|EdgiOS|OPiOS|OPT\/|GSA\//

/** @returns {'ios-safari'|'ios-other'|'android'|'desktop'} */
export function detectPlatform(nav = navigator) {
  const ua = nav.userAgent || ''
  // iPadOS 13+ se presenta como Mac, pero tiene pantalla táctil.
  const isIos = /iPhone|iPad|iPod/.test(ua) || (nav.platform === 'MacIntel' && nav.maxTouchPoints > 1)
  if (isIos) return IOS_OTHER_BROWSER.test(ua) ? 'ios-other' : 'ios-safari'
  if (/Android/.test(ua)) return 'android'
  return 'desktop'
}

/** True si la app ya se abre como app instalada (sin barra del navegador). */
export function isStandalone(win = window) {
  return Boolean(win.matchMedia?.('(display-mode: standalone)').matches || win.navigator.standalone === true)
}
