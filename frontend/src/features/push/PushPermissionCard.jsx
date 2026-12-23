import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import Button from '../../shared/forms/Button'
import { storage } from '../../utils/helpers.js'
import { usePushPermission } from './usePushPermission.js'
import './PushPermissionCard.css'
import { useTranslation } from 'react-i18next'

// «Ahora no» es una decisión de este dispositivo; Ajustes (T42d) sigue ofreciendo activarlas
export const PUSH_CARD_DISMISSED_KEY = 'asaltamontes.pushCardDismissed'

/**
 * T42c: flotante sobre la barra inferior (como el aviso de versión nueva) que ofrece las notificaciones. El permiso del navegador solo se pide al pulsar «Activar notificaciones»,
 * nunca al entrar. En iPhone solo funcionan con la app añadida a la pantalla de inicio: ahí enseña a instalarla.
 * Sin Web Push (navegador o servidor), con el permiso bloqueado o ya activados no ocupa sitio.
 */
export default function PushPermissionCard() {
  const { t } = useTranslation()
  const navigate = useNavigate()
  const { status, busy, error, enable } = usePushPermission()
  const [dismissed, setDismissed] = useState(() => storage.get(PUSH_CARD_DISMISSED_KEY, false) === true)

  if (dismissed || (status !== 'ask' && status !== 'ios-install')) return null

  const dismiss = () => {
    storage.set(PUSH_CARD_DISMISSED_KEY, true)
    setDismissed(true)
  }
  const install = status === 'ios-install'

  return (
    <section className="push-card" aria-label={t('home.notifications')}>
     <div className="push-card__box">
      <div className="push-card__text">
        <h2 className="push-card__title">{install ? t('home.push.installTitle') : t('home.push.title')}</h2>
        <p className="push-card__description">
          {install ? t('home.push.installText') : t('home.push.text')}
        </p>
        {error && <p className="push-card__error" role="alert">{error}</p>}
      </div>
      <div className="push-card__actions">
        <Button variant="ghost" size="small" onClick={dismiss}>{t('home.push.notNow')}</Button>
        {install
          ? <Button size="small" onClick={() => navigate('/settings/install')}>{t('home.push.howToInstall')}</Button>
          : <Button size="small" loading={busy} onClick={enable}>{t('home.push.enable')}</Button>}
      </div>
     </div>
    </section>
  )
}
