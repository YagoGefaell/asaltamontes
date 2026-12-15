import { useState } from 'react'
import { Link } from 'react-router-dom'
import Avatar from '../../../shared/ui/Avatar.jsx'
import CommunityName, { UserName } from '../../../shared/ui/VerifiedBadge.jsx'
import { useAuth } from '../../auth/hooks/useAuth.js'
import { useEventAttendance } from '../hooks/useEventAttendance.js'
import {
  EVENT_LEVELS, EVENT_TERRAINS, formatDateBadge, formatDistance, formatPaceRange, formatTime, formatWhen, hasStarted, isFull,
} from '../utils/eventFormat.js'
import { EventIcon, LevelBars } from './EventIcons.jsx'
import LiveLabel from './LiveLabel.jsx'
import { originState } from '../utils/eventOrigins.js'
import './EventCard.css'

const MAX_AVATARS = 3
const TERRAIN_ICONS = { ROAD: 'road', TRACK: 'track', TRAIL: 'mountain', MIXED: 'mixed' }

const firstName = (person) => (person?.fullName || person?.username || '').trim().split(/\s+/)[0]

/** «Quedada de Asaltamontes Vigo ✓» when the community signs it, «Quedada de Irene» otherwise (A-2). */
/** T60b: the public page shows the card without a link (the event itself needs a session). */
function Main({ asLink, to, state, className, children }) {
  return asLink ? <Link to={to} state={state} className={className}>{children}</Link> : <div className={className}>{children}</div>
}

function Organizer({ event }) {
  if (event.hostedByCommunity && event.communityName) {
    return (
      <p className="event-card__by">
        Quedada de <CommunityName name={event.communityName} verified={event.communityVerified} className="event-card__by-name" />
      </p>
    )
  }
  // The organizer goes to her own event, so the preview (oldest first) usually brings her name
  const organizer = (event.attendeePreview ?? []).find((p) => p.username === event.organizerUsername)
  const name = organizer?.fullName || event.organizerUsername
  if (!name) return null
  return (
    <p className="event-card__by">
      Quedada de <UserName name={name} verified={event.organizerVerified} className="event-card__by-name" />
    </p>
  )
}

/** Distance · level · terrain · pace, always icon and text (UX-1, UX-2). The compact card keeps the first two. */
function Chips({ event, compact }) {
  const chips = []
  // Compact (272 px, T59b): without the elevation, so the two chips fit without being cut
  const distance = formatDistance(event.distanceKm, compact ? null : event.elevationGainM)
  if (distance) chips.push(<span key="km" className="event-chip"><EventIcon name="route" />{distance}</span>)
  if (event.level && EVENT_LEVELS[event.level]) {
    chips.push(<span key="level" className="event-chip event-chip--level"><LevelBars level={event.level} />{EVENT_LEVELS[event.level]}</span>)
  }
  if (event.terrain && EVENT_TERRAINS[event.terrain]) {
    chips.push(<span key="terrain" className="event-chip"><EventIcon name={TERRAIN_ICONS[event.terrain]} />{EVENT_TERRAINS[event.terrain]}</span>)
  }
  const pace = formatPaceRange(event.paceMinSPerKm, event.paceMaxSPerKm)
  if (pace) chips.push(<span key="pace" className="event-chip"><EventIcon name="clock" />{pace}</span>)
  const shown = compact ? chips.slice(0, 2) : chips
  if (!compact && event.noOneLeftBehind) {
    shown.push(<span key="nobody" className="event-chip event-chip--nobody"><EventIcon name="heart" />Nadie se queda atrás</span>)
  }
  if (shown.length === 0) return null
  return <div className={`event-card__chips${compact ? ' event-card__chips--scroll' : ''}`}>{shown}</div>
}

/** T84: its tags in one quiet line, only in the full card (the compact one keeps two chips). */
function Tags({ event }) {
  const names = (event.tags ?? []).map((tag) => tag.name)
  if (names.length === 0) return null
  return <p className="event-card__tags">{names.join(' · ')}</p>
}

/**
 * Who goes (UX-4): faces and «Lucía y 5 más van · 6 de 12»; without a session only «6 de 12 van», no faces or names
 * (D-052.4). Without a place limit, no «de N».
 */
function Who({ event, anon, draft }) {
  if (draft) return <span className="event-card__who">Solo la ves tú</span>
  const count = event.attendeeCount ?? 0
  const of = event.capacity != null ? ` de ${event.capacity}` : ''
  const full = isFull(event)
  const preview = anon ? [] : (event.attendeePreview ?? []).slice(0, MAX_AVATARS)
  let text
  if (count === 0) {
    text = <>Aún no va nadie{of && <> · <b>0{of}</b></>}</>
  } else if (preview.length === 0) {
    text = <><b>{count}{of}</b> {count === 1 ? 'va' : 'van'}</>
  } else {
    const rest = count - 1
    const lead = event.myStatus === 'GOING' ? 'Vas tú' : firstName(preview[0])
    const verb = event.myStatus === 'GOING' ? '' : rest > 0 ? ' van' : ' va'
    text = <><b>{lead}</b>{rest > 0 ? ` y ${rest} más` : ''}{verb}{of && ` · ${count}${of}`}</>
  }
  return (
    <>
      {preview.length > 0 && (
        <span className="event-card__avatars" aria-hidden="true">
          {preview.map((p) => (
            <Avatar key={p.username} src={p.avatar?.thumb} name={p.fullName || p.username} size="sm" className="event-card__avatar" />
          ))}
        </span>
      )}
      <span className={`event-card__who${full ? ' event-card__who--full' : ''}`}>
        {text}
        {full && ' · completo'}
      </span>
    </>
  )
}

/** The one action of the card: «Voy» · «Ya vas» · «En espera» · «Lista de espera» · «Organizas», with the detail's join flow. */
function CardAction({ event, onChange, origin }) {
  const currentUser = useAuth()?.currentUser
  const [error, setError] = useState('')
  const { pending, join, leave } = useEventAttendance(event, onChange, { onError: setError, origin })
  const attempt = (action) => () => {
    setError('')
    return action()
  }
  if (event.status === 'FINISHED') return null
  if (currentUser?.username && event.organizerUsername === currentUser.username) {
    return <span className="event-card__tag"><EventIcon name="flag" />Organizas</span>
  }
  let button
  if (event.myStatus === 'GOING') {
    button = (
      <button type="button" className="event-card__btn event-card__btn--going" onClick={attempt(leave)} disabled={pending} aria-label="Ya vas. Pulsa para salir de la quedada">
        Ya vas<EventIcon name="check" />
      </button>
    )
  } else if (event.myStatus === 'WAITLIST') {
    button = (
      <button type="button" className="event-card__btn event-card__btn--wait" onClick={attempt(leave)} disabled={pending} aria-label="En lista de espera. Pulsa para salir">
        En espera
      </button>
    )
  } else if (hasStarted(event)) {
    // T56a: started, so no joining (the card already says «En curso»)
    return null
  } else {
    const full = isFull(event)
    button = (
      <button type="button" className={`event-card__btn ${full ? 'event-card__btn--wait' : 'event-card__btn--primary'}`} onClick={attempt(join)} disabled={pending}>
        {full ? 'Lista de espera' : 'Voy'}
      </button>
    )
  }
  return (
    <>
      {button}
      {error && <span className="event-card__error" role="alert">{error}</span>}
    </>
  )
}

/**
 * The one event card (T58b, UX-1, D-053), the same in every list: the date block (month, day, weekday and the year
 * when it is not this one), when in natural language with the place, title, who organizes, chips, who goes and one
 * action. `variant`: 'full' (lists) or 'compact' (the strip of Home, two chips). `grouped`: the list already shows the
 * day in a header, so the block gives the time. `draft` (T57c): one of her drafts. `onChange` gets the event after
 * joining or leaving; without it the card keeps the change itself. Without a session, only the number of people.
 * `origin` (T69a, EVENT_ORIGINS): the surface the card is in, measured when she opens it or joins from it.
 */
export default function EventCard({ event: given, onChange, grouped = false, draft = false, variant = 'full', asLink = true, origin }) {
  const currentUser = useAuth()?.currentUser
  const [own, setOwn] = useState(null)
  const event = !onChange && own?.id === given.id ? own : given
  const anon = !currentUser
  const compact = variant === 'compact'
  const cancelled = event.status === 'CANCELLED'
  const badge = formatDateBadge(event.startsAt, event.timezone)
  const time = formatTime(event.startsAt, event.timezone)
  const place = event.meetingPointName || event.city
  const live = event.inProgress
  // In progress: a quiet «● En curso» in the when line, the block stays the date or time (Yago, PR 463)
  const when = grouped ? null : live ? `desde las ${time}` : formatWhen(event.startsAt, event.timezone)
  const className = ['event-card', compact && 'event-card--compact', draft && 'event-card--draft', cancelled && 'event-card--cancel']
    .filter(Boolean)
    .join(' ')

  let action = null
  if (draft) action = <span className="event-card__state event-card__state--draft">Borrador</span>
  else if (cancelled) action = <span className="event-card__state event-card__state--cancel">Cancelada</span>
  else if (!anon) action = <CardAction event={event} onChange={onChange ?? setOwn} origin={origin} />

  return (
    <article className={className}>
      <Main asLink={asLink} to={`/events/${event.id}`} state={originState(origin)} className="event-card__main">
        <div className="event-card__date" aria-hidden="true">
          {grouped ? (
            <span className="event-card__time">{time}</span>
          ) : (
            <>
              <span className="event-card__month">{badge.month}</span>
              <span className="event-card__day">{badge.day}</span>
              <span className="event-card__weekday">{badge.weekday}</span>
              {badge.year && <span className="event-card__year">{badge.year}</span>}
            </>
          )}
        </div>
        <div className="event-card__head">
          {(live || when || place) && (
            <p className="event-card__when">
              {live && <><LiveLabel />{(when || place) && ' · '}</>}
              {when}
              {when && place && ' · '}
              {place && <span className="event-card__place">{place}</span>}
            </p>
          )}
          <h3 className="event-card__title">{event.title}</h3>
          <Organizer event={event} />
        </div>
        <Chips event={event} compact={compact} />
        {!compact && <Tags event={event} />}
      </Main>
      <div className="event-card__foot">
        <Who event={event} anon={anon} draft={draft} />
        {action}
      </div>
    </article>
  )
}
