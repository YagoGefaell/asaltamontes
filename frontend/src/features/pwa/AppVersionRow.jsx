import { usePwaUpdate } from '../../hooks/usePwaUpdate'
import { formatAge } from '../notifications/utils/notificationText'
import { useInstallApp } from './useInstallApp'
import Button from '../../shared/forms/Button'
import './AppVersionRow.css'

const BUILD = typeof __APP_VERSION__ === 'undefined' ? 'Versión de desarrollo' : __APP_VERSION__
const COMMIT = typeof __APP_COMMIT__ === 'undefined' ? '' : __APP_COMMIT__

/**
 * BUG-106 (pantalla «Versión de la app» de Ajustes): qué versión tiene, si está al día, cuándo se comprobó por última vez
 * y cómo se usa; y la única forma de actualizar después de «Más tarde» en la franja. Con una versión nueva en espera
 * ofrece «Actualizar ahora»; si no, «Buscar actualizaciones».
 */
export default function AppVersionRow() {
  const { needRefresh, checkState, lastCheckedAt, update, checkForUpdates } = usePwaUpdate()
  const { standalone } = useInstallApp()

  const status = needRefresh
    ? 'Hay una versión nueva'
    : { checking: 'Buscando…', upToDate: 'Ya tienes la última versión', offline: 'Sin conexión, no se ha podido comprobar' }[checkState] || 'Al día'

  const rows = [
    ['Compilación', COMMIT ? `${BUILD} · ${COMMIT}` : BUILD],
    ['Estado', status],
    ['Última comprobación', lastCheckedAt ? formatAge(lastCheckedAt.toISOString()) : 'En esta sesión, aún no'],
    ['Se usa como', standalone ? 'App instalada' : 'Navegador'],
  ]

  return (
    <div className="app-version-row">
      <dl className="app-version-row__list" role="status">
        {rows.map(([label, value]) => (
          <div key={label} className="app-version-row__item">
            <dt>{label}</dt>
            <dd>{value}</dd>
          </div>
        ))}
      </dl>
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
