// Guarda el evento `beforeinstallprompt` de Chrome/Android. Se dispara al cargar la página, mucho antes
// de que se abra Ajustes, así que el listener se registra al arrancar (main.jsx) y no en el componente.

let state = { deferred: null, installed: false }
const listeners = new Set()
let started = false

function update(next) {
  state = { ...state, ...next }
  listeners.forEach((listener) => listener())
}

export function initInstallPrompt(win = window) {
  if (started) return
  started = true
  win.addEventListener('beforeinstallprompt', (event) => {
    event.preventDefault() // nada de mini-barra automática: la instalación se ofrece desde Ajustes
    update({ deferred: event })
  })
  win.addEventListener('appinstalled', () => update({ deferred: null, installed: true }))
}

export function subscribeInstallPrompt(listener) {
  listeners.add(listener)
  return () => listeners.delete(listener)
}

export const getInstallPromptState = () => state

/** Lanza el diálogo nativo. Devuelve `true` si la usuaria acepta. */
export async function promptInstall() {
  const { deferred } = state
  if (!deferred) return false
  update({ deferred: null }) // el evento solo se puede usar una vez
  await deferred.prompt()
  const { outcome } = await deferred.userChoice
  if (outcome === 'accepted') update({ installed: true })
  return outcome === 'accepted'
}

// Solo para tests
export function resetInstallPromptForTests() {
  state = { deferred: null, installed: false }
  started = false
  listeners.clear()
}
