import './RotateNotice.css'

/** BUG-115: la app es vertical. El manifest solo lo impone en la PWA de Android; en el navegador y en iOS tapamos la pantalla en horizontal (solo móviles: el CSS exige puntero táctil y poca altura). */
export default function RotateNotice() {
  return (
    <div className="rotate-notice" role="alert">
      <p className="rotate-notice__title">Gira el móvil</p>
      <p className="rotate-notice__text">Asaltamontes se usa en vertical.</p>
    </div>
  )
}
