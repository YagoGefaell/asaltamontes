import { useEffect } from 'react'

// Por debajo de esta diferencia con el viewport de diseño no consideramos que haya teclado
// (la barra de direcciones de iOS/Android también cambia la altura unos 50-100 px).
const KEYBOARD_MIN_DELTA = 150

/**
 * Mientras `active`, publica la altura visible real (descontando el teclado) en `--vv-height` y marca
 * `<html data-keyboard="open">`. En iOS Safari el teclado no redimensiona el viewport de diseño: sin esto
 * el compositor del chat queda tapado y la página salta. `100dvh` no basta porque no reacciona al teclado.
 * También publica `--vv-offset-top` (T29ae). Las hojas de estilo usan `var(--vv-height, 100dvh)`.
 */
export function useVisualViewport(active = true) {
  useEffect(() => {
    const vv = window.visualViewport
    if (!active || !vv) return undefined
    const root = document.documentElement

    const sync = () => {
      root.style.setProperty('--vv-height', `${Math.round(vv.height)}px`)
      // iOS desplaza el viewport visual dentro del de diseño al enfocar: el contenedor lo sigue para quedar anclado.
      root.style.setProperty('--vv-offset-top', `${Math.round(vv.offsetTop)}px`)
      const keyboardOpen = window.innerHeight - vv.height > KEYBOARD_MIN_DELTA
      if (keyboardOpen) root.dataset.keyboard = 'open'
      else delete root.dataset.keyboard
      if (vv.offsetTop > 0) window.scrollTo(0, 0)
    }

    sync()
    vv.addEventListener('resize', sync)
    vv.addEventListener('scroll', sync)
    return () => {
      vv.removeEventListener('resize', sync)
      vv.removeEventListener('scroll', sync)
      root.style.removeProperty('--vv-height')
      root.style.removeProperty('--vv-offset-top')
      delete root.dataset.keyboard
    }
  }, [active])
}
