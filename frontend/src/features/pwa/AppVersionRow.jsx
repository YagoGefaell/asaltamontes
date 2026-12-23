import { useTranslation } from 'react-i18next'
import { usePwaUpdate } from '../../hooks/usePwaUpdate'
import { formatAge } from '../notifications/utils/notificationText'
import { useInstallApp } from './useInstallApp'
import Button from '../../shared/forms/Button'
import './AppVersionRow.css'

const BUILD = typeof __APP_VERSION__ === 'undefined' ? null : __APP_VERSION__
const COMMIT = typeof __APP_COMMIT__ === 'undefined' ? '' : __APP_COMMIT__

/**
 * BUG-106 (pantalla «Versión de la app» de Ajustes): qué versión tiene, si está al día, cuándo se comprobó por última vez
 * y cómo se usa; y la única forma de actualizar después de «Más tarde» en la franja. Con una versión nueva en espera
 * ofrece «Actualizar ahora»; si no, «Buscar actualizaciones».
 */
export default function AppVersionRow() {
  const { t } = useTranslation()
  const { needRefresh, checkState, lastCheckedAt, update, checkForUpdates } = usePwaUpdate()
  const { standalone } = useInstallApp()

  const status = needRefresh
    ? t('appVersion.newVersion')
    : ['checking', 'upToDate', 'offline'].includes(checkState) ? t(`appVersion.${checkState}`) : t('appVersion.current')
  const build = BUILD ?? t('appVersion.development')

  const rows = [
    [t('appVersion.build'), COMMIT ? `${build} · ${COMMIT}` : build],
    [t('appVersion.status'), status],
    [t('appVersion.lastCheck'), lastCheckedAt ? formatAge(lastCheckedAt.toISOString()) : t('appVersion.notYet')],
    [t('appVersion.usedAs'), standalone ? t('appVersion.installed') : t('appVersion.browser')],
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
        <Button size="small" onClick={update}>{t('appVersion.update')}</Button>
      ) : (
        <Button size="small" variant="outline" loading={checkState === 'checking'} onClick={checkForUpdates}>
          {t('appVersion.check')}
        </Button>
      )}
    </div>
  )
}
