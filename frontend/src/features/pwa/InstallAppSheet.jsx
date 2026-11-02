import BottomSheet from '../../shared/ui/BottomSheet'
import Button from '../../shared/forms/Button'
import { useInstallApp } from './useInstallApp'
import './InstallAppSheet.css'

function Steps({ items }) {
  return (
    <ol className="install-sheet__steps">
      {items.map((item) => <li key={item}>{item}</li>)}
    </ol>
  )
}

/** Hoja «Instalar app»: el contenido depende de la plataforma (T26c). */
export default function InstallAppSheet({ open, onClose }) {
  const { platform, canPrompt, install } = useInstallApp()

  const handleInstall = async () => {
    await install()
    onClose()
  }

  return (
    <BottomSheet open={open} title="Instalar app" onClose={onClose}>
      <div className="install-sheet">
        <p>Ábrela desde tu pantalla de inicio, a pantalla completa y sin buscarla en el navegador.</p>

        {platform === 'android' && (canPrompt ? (
          <Button onClick={handleInstall}>Instalar</Button>
        ) : (
          <Steps items={['Abre el menú ⋮ de Chrome.', 'Elige «Instalar aplicación» o «Añadir a pantalla de inicio».']} />
        ))}

        {platform === 'ios-other' && (
          <p className="install-sheet__warning">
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
            <p className="install-sheet__note">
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
    </BottomSheet>
  )
}
