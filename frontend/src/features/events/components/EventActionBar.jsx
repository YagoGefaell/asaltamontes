import { useEffect, useRef, useState } from 'react'
import Button from '../../../shared/forms/Button.jsx'
import { EventIcon } from './EventIcons.jsx'
import { cheerFor, hasStarted, isFull } from '../utils/eventFormat.js'
import './EventActionBar.css'

const CHEER_MS = 2600

/**
 * The action of the event, fixed at the bottom within reach of the thumb (UX-18, A-4): «Voy» and «Puede que sí»;
 * full, «Lista de espera»; in, «Ya vas · Cancelar». Tapping «Voy» turns the bar into «¡Te esperamos el domingo!» for a
 * moment (UX-12), with no pop-up; the bounce goes with reduced motion (CSS). Nothing for the organizer, a draft, a
 * cancelled or finished event, or once it started for someone who is not in. `highlightLeave` (T80c, from the 24 h
 * reminder of a series) brings «Cancelar» / «Salir» forward: it leaves only this one, as «Esta semana no puedo» would.
 */
export default function EventActionBar({ event, isOrganizer = false, pending = false, highlightLeave = false, onJoin, onMaybe, onLeave }) {
  // The cheer only for the «Voy» she just tapped, and only while she has a place (the waitlist is no confirmation)
  const [joinedAt, setJoinedAt] = useState(null)
  const timer = useRef(null)
  useEffect(() => () => clearTimeout(timer.current), [])
  const status = event.myStatus
  const cheer = joinedAt != null && status === 'GOING'

  if (isOrganizer || ['DRAFT', 'CANCELLED', 'FINISHED'].includes(event.status)) return null
  // BUG-154: once it was celebrated there is nothing to join or leave; «¿Fuiste?» takes over (T79)
  if (event.celebratedAt) return null
  const inIt = status === 'GOING' || status === 'WAITLIST' || status === 'MAYBE'
  if (hasStarted(event) && !inIt) return null

  const join = () => {
    setJoinedAt(Date.now())
    clearTimeout(timer.current)
    timer.current = setTimeout(() => setJoinedAt(null), CHEER_MS)
    onJoin()
  }

  const leaveProps = highlightLeave
    ? { variant: 'outline', className: 'event-bar__leave event-bar__leave--asked' }
    : { variant: 'ghost', className: 'event-bar__leave' }

  let content
  if (cheer) {
    content = (
      <p className="event-bar__cheer" role="status">
        {cheerFor(event.startsAt, event.timezone)}
        <EventIcon name="check" />
      </p>
    )
  } else if (status === 'GOING') {
    content = (
      <>
        <span className="event-bar__state event-bar__state--going">Ya vas<EventIcon name="check" /></span>
        <Button {...leaveProps} onClick={onLeave} disabled={pending} aria-label="Cancelar mi plaza">Cancelar</Button>
      </>
    )
  } else if (status === 'WAITLIST') {
    const position = event.myWaitlistPosition > 0 ? ` · ${event.myWaitlistPosition}.ª` : ''
    content = (
      <>
        <span className="event-bar__state">En espera{position}</span>
        <Button {...leaveProps} onClick={onLeave} disabled={pending} aria-label="Salir de la lista de espera">Salir</Button>
      </>
    )
  } else if (hasStarted(event)) {
    // She said «Puede que sí» and it started: she can still take it back
    content = <Button variant="ghost" onClick={onLeave} disabled={pending}>Quitar «Puede que sí»</Button>
  } else {
    const maybe = status === 'MAYBE'
    content = (
      <>
        <Button
          variant="secondary"
          className={maybe ? 'event-bar__maybe event-bar__maybe--on' : 'event-bar__maybe'}
          onClick={maybe ? onLeave : onMaybe}
          disabled={pending}
          aria-pressed={maybe}
        >
          Puede que sí{maybe && <EventIcon name="check" />}
        </Button>
        <Button onClick={join} disabled={pending} className="event-bar__main">
          {isFull(event) ? 'Lista de espera' : 'Voy'}
        </Button>
      </>
    )
  }

  return (
    <div className="event-bar" role="group" aria-label="Apuntarse">
      <div className="event-bar__inner">{content}</div>
    </div>
  )
}
