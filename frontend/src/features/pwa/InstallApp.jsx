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
  const { platform, canPrompt, install, standalone } = useInstallApp()

  const handleInstall = async () => {
    await install()
    onDone()
  }

  if (standalone) {
    return (
      <div className="install-app">
        <p>Ya estás usando la app instalada.</p>
      </div>
    )
  }

  return (
    <div className="install-app">
      <p>Ábrela desde tu pantalla de inicio, a pantalla completa y sin buscarla en el navegador.</p>

      {platform === 'android' && (canPrompt ? (
        <Button onClick={handleInstall}>Instalar</Button>
      ) : (
        <Steps items={['Abre el menú ⋮ de Chrome.', 'Elige «Instalar aplicación» o «Añadir a pantalla de inicio».']} />
      ))}

      {platform === 'ios-other' && (
        <p className="install-app__warning">
          En iPhone y iPad solo se puede instalar desde Safari. Abre esta página en Safari y sigue estos pasos.
        </p>
      )}
      {(platform === 'ios-safari' || platform === 'ios-other') && (
        <>
          <Steps items={[
            'Toca el botón Compartir de Safari.',
            'Elige «Añadir a pantalla de inicio».',
            'Toca «Añadir».',
          ]} />
          <p className="install-app__note">
            La app instalada guarda su propia sesión: tendrás que iniciar sesión una vez dentro de ella.
          </p>
        </>
      )}

      {platform === 'desktop' && (canPrompt ? (
        <Button onClick={handleInstall}>Instalar</Button>
      ) : (
        <p>En Chrome o Edge, pulsa el icono de instalar que aparece al final de la barra de direcciones.</p>
      ))}
    </div>
  )
}
