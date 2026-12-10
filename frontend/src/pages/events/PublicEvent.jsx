import { useEffect, useState } from 'react'
import { Link, Navigate, useParams } from 'react-router-dom'
import { useAuth } from '../../features/auth/hooks/useAuth.js'
import EventCard from '../../features/events/components/EventCard.jsx'
import { EVENT_ORIGINS } from '../../features/events/utils/eventOrigins.js'
import { getPublicEventRequest } from '../../features/events/services/publicEvents.service.js'
import Skeleton from '../../shared/ui/Skeleton.jsx'
import './PublicEvent.css'

/**
 * T60b: the page of a shared public event for someone without a session (the link /q/<id> leads here). The card in its
 * variant without faces or names (D-052.4), only the city (D-056.3), and one action: «Voy», which leads to signing up.
 * With a session, straight to the event.
 */
export default function PublicEvent() {
  const { id } = useParams()
  const { isAuthenticated, checkingAuth } = useAuth()
  const [event, setEvent] = useState(null)
  const [missing, setMissing] = useState(false)

  useEffect(() => {
    if (checkingAuth || isAuthenticated) return undefined
    let active = true
    getPublicEventRequest(id)
      .then((found) => active && setEvent(found))
      .catch(() => active && setMissing(true))
    return () => {
      active = false
    }
  }, [id, checkingAuth, isAuthenticated])

  if (checkingAuth) return null
  if (isAuthenticated) return <Navigate to={`/events/${id}`} replace state={{ origin: EVENT_ORIGINS.LINK }} />

  const back = { from: `/events/${id}` }
  return (
    <div className="public-event">
      <header className="public-event__header">
        <span className="public-event__brand">Asaltamontes Female</span>
        <Link to="/login" state={back} className="public-event__login">Ya tengo cuenta</Link>
      </header>
      <p className="public-event__promise">Encuentra con quién salir a correr esta semana.</p>
      {missing ? (
        <div className="public-event__missing">
          <p>Esta quedada no está disponible.</p>
          <Link to="/access">Ir a Asaltamontes Female</Link>
        </div>
      ) : event ? (
        <>
          <EventCard event={{ ...event, hostedByCommunity: Boolean(event.communityName), communityVerified: true }} asLink={false} />
          <Link to={`/register?evento=${encodeURIComponent(id)}`} state={back} className="public-event__go">Voy</Link>
        </>
      ) : (
        <Skeleton height="180px" />
      )}
    </div>
  )
}
