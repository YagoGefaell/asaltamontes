import Button from '../../../shared/forms/Button.jsx'
import './AttendButton.css'
import { hasStarted, isFull } from '../utils/eventFormat.js'

/**
 * Main action of an event according to its state: join, inside (tap to leave), waitlist (tap to leave),
 * full (join the waitlist), started (no joining, T56a), cancelled / finished. Presentational: the state lives in useEventAttendance.
 */
export default function AttendButton({ event, isOrganizer = false, pending = false, onJoin, onLeave }) {
  if (event.status === 'CANCELLED') {
    return <Button variant="secondary" disabled>Cancelado</Button>
  }
  if (event.status === 'FINISHED') {
    return <Button variant="secondary" disabled>Finalizada</Button>
  }
  // The organizer needs no button: the detail shows «Eres la organizadora» as a label next to the title
  if (isOrganizer) return null
  if (event.myStatus === 'GOING') {
    return (
      <Button variant="outline" className="attend-joined" onClick={onLeave} disabled={pending} aria-label="Apuntada. Pulsa para salir de la quedada">
        Apuntada
      </Button>
    )
  }
  if (event.myStatus === 'WAITLIST') {
    const label = 'En lista de espera'
    return (
      <Button variant="outline" onClick={onLeave} disabled={pending} aria-label={`${label}. Pulsa para salir de la lista`}>
        {label}
      </Button>
    )
  }
  // T56a: once it has started nobody joins any more (she can still leave above if she was in)
  if (hasStarted(event)) {
    return <Button variant="secondary" disabled>Ya ha empezado</Button>
  }
  if (isFull(event)) {
    return (
      <Button onClick={onJoin} disabled={pending}>
        Completo · apuntarme a la lista
      </Button>
    )
  }
  return (
    <Button onClick={onJoin} disabled={pending}>
      Apuntarme
    </Button>
  )
}
