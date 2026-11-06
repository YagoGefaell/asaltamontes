import { useOnlineStatus } from '../../hooks/useOnlineStatus.js'
import { usePwaUpdate } from '../../hooks/usePwaUpdate.js'
import Button from '../forms/Button.jsx'
import './PwaStatus.css'

/** T26b: aviso de versión nueva y de falta de conexión. Franja sobre la barra inferior, sin ventanas ni toasts. */
export default function PwaStatus() {
  const online = useOnlineStatus()
  const { noticeVisible, update, dismiss } = usePwaUpdate()

  if (online && !noticeVisible) return null

  return (
    <div className="pwa-status">
      {!online && (
        <p className="pwa-status__row pwa-status__row--offline" role="status">
          Sin conexión. Puede que no esté al día.
        </p>
      )}
      {noticeVisible && (
        <div className="pwa-status__row" role="status">
          <span className="pwa-status__text">Versión nueva</span>
          <Button size="small" variant="ghost" onClick={update}>Actualizar</Button>
          <Button size="small" variant="ghost" onClick={dismiss}>Más tarde</Button>
        </div>
      )}
    </div>
  )
}
