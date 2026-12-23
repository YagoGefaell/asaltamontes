import { useTranslation } from 'react-i18next'
import Button from '../../shared/forms/Button'
import { useInstallApp } from './useInstallApp'
import './InstallApp.css'

function Steps({ items }) {
  return (
    <ol className="install-app__steps">
      {items.map((item) => <li key={item}>{item}</li>)}
    </ol>
  )
}

/** «Instalar app»: el contenido depende de la plataforma (T26c; pantalla propia desde T29z). */
export default function InstallApp({ onDone }) {
  const { t } = useTranslation()
  const { platform, canPrompt, install, standalone } = useInstallApp()

  const handleInstall = async () => {
    await install()
    onDone()
  }

  if (standalone) {
    return (
      <div className="install-app">
        <p>{t('install.installed')}</p>
      </div>
    )
  }

  return (
    <div className="install-app">
      <p>{t('install.intro')}</p>

      {platform === 'android' && (canPrompt ? (
        <Button onClick={handleInstall}>{t('install.install')}</Button>
      ) : (
        <Steps items={[t('install.androidMenu'), t('install.androidChoose')]} />
      ))}

      {platform === 'ios-other' && (
        <p className="install-app__warning">
          {t('install.iosOther')}
        </p>
      )}
      {(platform === 'ios-safari' || platform === 'ios-other') && (
        <>
          <Steps items={[
            t('install.iosShare'),
            t('install.iosAddHome'),
            t('install.iosAdd'),
          ]} />
          <p className="install-app__note">
            {t('install.session')}
          </p>
        </>
      )}

      {platform === 'desktop' && (canPrompt ? (
        <Button onClick={handleInstall}>{t('install.install')}</Button>
      ) : (
        <p>{t('install.desktop')}</p>
      ))}
    </div>
  )
}
