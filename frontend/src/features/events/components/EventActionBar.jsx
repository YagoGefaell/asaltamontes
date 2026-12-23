import { useEffect, useRef, useState } from 'react'
import Button from '../../../shared/forms/Button.jsx'
import { EventIcon } from './EventIcons.jsx'
import { cheerFor, hasStarted, isFull } from '../utils/eventFormat.js'
import './EventActionBar.css'
import { useTranslation } from 'react-i18next'

const CHEER_MS = 2600

/**
 * The action of the event, fixed at the bottom within reach of the thumb (UX-18, A-4): «Voy» and «Puede que sí»;
 * full, «Lista de espera»; in, «Cancelar · Ya vas» (her state on the right, where «Voy» was). Tapping «Voy» turns the bar into «¡Te esperamos el domingo!» for a
 * moment (UX-12), with no pop-up; the bounce goes with reduced motion (CSS). Nothing for the organizer, a draft, a
 * cancelled or finished event, or once it started for someone who is not in.
 */
export default function EventActionBar({ event, isOrganizer = false, pending = false, onJoin, onMaybe, onLeave }) {
  const { t } = useTranslation()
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
        <Button variant="ghost" onClick={onLeave} disabled={pending} aria-label={t('events.action.cancelLabel')}>{t('events.action.cancel')}</Button>
        <span className="event-bar__state event-bar__state--going">{t('events.action.going')}<EventIcon name="check" /></span>
      </>
    )
  } else if (status === 'WAITLIST') {
    const position = event.myWaitlistPosition > 0 ? ` · ${t('events.action.position', { position: event.myWaitlistPosition })}` : ''
    content = (
      <>
        <span className="event-bar__state">{t('events.action.waiting')}{position}</span>
        <Button variant="ghost" onClick={onLeave} disabled={pending} aria-label={t('events.action.leaveWaitlistLabel')}>{t('events.action.leave')}</Button>
      </>
    )
  } else if (hasStarted(event)) {
    // She said «Puede que sí» and it started: she can still take it back
    content = <Button variant="ghost" onClick={onLeave} disabled={pending}>{t('events.action.removeMaybe')}</Button>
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
          {t('events.action.maybe')}{maybe && <EventIcon name="check" />}
        </Button>
        <Button onClick={join} disabled={pending} className="event-bar__main">
          {isFull(event) ? t('events.action.waitlist') : t('events.action.join')}
        </Button>
      </>
    )
  }

  return (
    <div className="event-bar" role="group" aria-label={t('events.action.label')}>
      <div className="event-bar__inner">{content}</div>
    </div>
  )
}
