import { usePwaUpdate } from '../../hooks/usePwaUpdate'
import Button from '../../shared/forms/Button'
import './AppVersionRow.css'

const BUILT = typeof __APP_VERSION__ === 'undefined' ? 'versión de desarrollo' : `compilada el ${__APP_VERSION__}`

/**
 * BUG-106: la versión de la app y, desde aquí, la única forma de actualizar después de «Más tarde» en la franja.
 * Con una versión nueva en espera ofrece «Actualizar ahora»; si no, «Buscar actualizaciones».
 */
export default function AppVersionRow() {
  const { needRefresh, checkState, update, checkForUpdates } = usePwaUpdate()

  const status = needRefresh
    ? 'Hay una versión nueva'
    : { checking: 'Buscando…', upToDate: 'Ya tienes la última versión', offline: 'Sin conexión' }[checkState]

  return (
    <div className="app-version-row">
      <div className="app-version-row__text">
        <span className="app-version-row__title">Versión de la app</span>
        <span className="app-version-row__detail">{BUILT}</span>
        {status && <span className="app-version-row__status" role="status">{status}</span>}
      </div>
      {needRefresh ? (
        <Button size="small" onClick={update}>Actualizar ahora</Button>
      ) : (
        <Button size="small" variant="outline" loading={checkState === 'checking'} onClick={checkForUpdates}>
          Buscar actualizaciones
        </Button>
      )}
    </div>
  )
}
