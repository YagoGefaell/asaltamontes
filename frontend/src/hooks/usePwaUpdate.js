import { useContext } from 'react'
import { PwaUpdateContext } from '../features/pwa/pwaUpdateContext.js'

export { UPDATE_CHECK_MS } from '../features/pwa/pwaUpdateContext.js'

const NO_PWA = {
  needRefresh: false,
  noticeVisible: false,
  checkState: 'idle',
  lastCheckedAt: null,
  update: () => {},
  dismiss: () => {},
  checkForUpdates: () => {},
}

/** Estado de actualización de la app (BUG-106). Sin proveedor (tests, pantallas aisladas) no hay nada que actualizar. */
export function usePwaUpdate() {
  return useContext(PwaUpdateContext) ?? NO_PWA
}
