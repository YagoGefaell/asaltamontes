import { Link } from 'react-router-dom'
import Avatar from '../../../shared/ui/Avatar.jsx'
import Button from '../../../shared/forms/Button.jsx'
import { useAuth } from '../../auth/hooks/useAuth.js'
import { useState } from 'react'
import { useEventAttendance } from '../hooks/useEventAttendance.js'
import { formatDateBadge, formatDistance, formatEventDateTime, formatPlaces, formatTime, hasStarted, isFull } from '../utils/eventFormat.js'
import './EventCard.css'
import './AttendButton.css'

const MAX_AVATARS = 3

/** Small join / leave button of the card. Only mounted when the list can update the event (`onChange`). */
function CardAttend({ event, onChange }) {
  const { currentUser } = useAuth()
  const [error, setError] = useState('')
  const { pending, join, leave } = useEventAttendance(event, onChange, { onError: setError })
  const attempt = (action) => () => {
    setError('')
    return action()
  }
  const username = currentUser?.username
  if (event.status === 'CANCELLED' || event.status === 'FINISHED') return null
  if (username && event.organizerUsername === username) return <span className="event-card__badge">Organizas</span>
  const withError = (button) => (
    <>
      {button}
      {error && <span className="event-card__error" role="alert">{error}</span>}
    </>
  )
  if (event.myStatus === 'GOING') {
    return withError(<Button size="small" variant="outline" className="attend-joined" onClick={attempt(leave)} disabled={pending} aria-label="Apuntada. Pulsa para salir de la quedada">Apuntada</Button>)
  }
  if (event.myStatus === 'WAITLIST') {
    return withError(<Button size="small" variant="outline" onClick={attempt(leave)} disabled={pending}>En lista de espera</Button>)
  }
  // T56a: started, so no joining (the date block already says «Ahora»)
  if (hasStarted(event)) return null
  return withError(
    <Button size="small" variant="secondary" className="event-card__join" onClick={attempt(join)} disabled={pending}>
      {isFull(event) ? 'Lista de espera' : 'Apuntarme'}
    </Button>,
  )
}

/**
 * Card of a listing (T29e): orange date block, title, metadata in two short lines, stacked avatars (when the
 * listing sends `attendeePreview`) and "Apuntarme". With `onChange` the join button works from the list. In progress, the
 * block turns turquoise and says «Ahora». `grouped`: the list already shows the day in a header, so the block gives the time.
 * `draft` (T57c): one of her drafts, labelled «Borrador» instead of the join button.
 */
export default function EventCard({ event, onChange, grouped = false, draft = false }) {
  const { day, month } = formatDateBadge(event.startsAt, event.timezone)
  const time = formatTime(event.startsAt, event.timezone)
  const distance = formatDistance(event.distanceKm, event.elevationGainM)
  const place = event.meetingPointName || event.city
  const when = grouped
    ? [event.inProgress ? `desde las ${time}` : null, place].filter(Boolean).join(' · ')
    : [formatEventDateTime(event.startsAt, event.timezone), place].filter(Boolean).join(' · ')
  const full = isFull(event)
  const preview = (event.attendeePreview ?? []).slice(0, MAX_AVATARS)

  return (
    <article className="event-card">
      <Link to={`/events/${event.id}`} className="event-card__main">
        <div className={`event-card__date${event.inProgress ? ' event-card__date--live' : ''}`} aria-hidden="true">
          {event.inProgress ? (
            <span className="event-card__live">Ahora</span>
          ) : grouped ? (
            <span className="event-card__time">{time}</span>
          ) : (
            <>
              <span className="event-card__day">{day}</span>
              <span className="event-card__month">{month}</span>
            </>
          )}
        </div>
        <div className="event-card__body">
          <h3 className="event-card__title">{event.title}</h3>
          {(when || event.inProgress) && (
            <p className="event-card__meta">
              {event.inProgress && <span className="event-card__sr">En curso · </span>}
              {when}
            </p>
          )}
          {distance && <p className="event-card__meta">{distance}</p>}
        </div>
      </Link>
      <div className="event-card__footer">
        <div className="event-card__people">
          {preview.length > 0 && (
            <span className="event-card__avatars" aria-hidden="true">
              {preview.map((p) => (
                <Avatar key={p.username} src={p.avatar?.thumb} name={p.fullName || p.username} size="sm" className="event-card__avatar" />
              ))}
            </span>
          )}
          <span className={`event-card__places${full ? ' event-card__places--full' : ''}`}>
            {formatPlaces(event.attendeeCount, event.capacity)}
            {full && ' · completo'}
          </span>
        </div>
        {draft ? <span className="event-card__badge">Borrador</span> : onChange && <CardAttend event={event} onChange={onChange} />}
      </div>
    </article>
  )
}
