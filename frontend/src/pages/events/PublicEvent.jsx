import { useEffect, useState } from 'react'
import { Link, Navigate, useParams } from 'react-router-dom'
import { useAuth } from '../../features/auth/hooks/useAuth.js'
import EventCard from '../../features/events/components/EventCard.jsx'
import { EVENT_ORIGINS } from '../../features/events/utils/eventOrigins.js'
import { getPublicEventRequest } from '../../features/events/services/publicEvents.service.js'
import ConnectionNotice from '../../shared/ui/ConnectionNotice.jsx'
import EmptyState from '../../shared/ui/EmptyState.jsx'
import Skeleton from '../../shared/ui/Skeleton.jsx'
import logo from '../../assets/logo01.png'
import './PublicEvent.css'
import { useTranslation } from 'react-i18next'

/**
 * T60b: the page of a shared public event for someone without a session (the link /q/<id> leads here). The card in its
 * variant without faces or names (D-052.4), only the city (D-056.3), and one action: «Voy», which leads to signing up.
 * With a session, straight to the event.
 * T122: a server answer (404 and other 4xx) means it is not available; no answer (network, timeout) or a server error
 * (5xx, 429) means it could not be loaded, with «Reintentar».
 */
function failureOf(error) {
  const status = error?.status
  if (!status) return 'connection'
  if (status >= 500 || status === 429) return 'server'
  return 'missing'
}

export default function PublicEvent() {
  const { t } = useTranslation()
  const { id } = useParams()
  const { isAuthenticated, checkingAuth } = useAuth()
  const [event, setEvent] = useState(null)
  const [failure, setFailure] = useState(null)
  const [attempt, setAttempt] = useState(0)

  useEffect(() => {
    if (checkingAuth || isAuthenticated) return undefined
    let active = true
    getPublicEventRequest(id)
      .then((found) => active && setEvent(found))
      .catch((error) => active && setFailure(failureOf(error)))
    return () => {
      active = false
    }
  }, [id, checkingAuth, isAuthenticated, attempt])

  const retry = () => {
    setFailure(null)
    setAttempt((n) => n + 1)
  }

  if (checkingAuth) return null
  if (isAuthenticated) return <Navigate to={`/events/${id}`} replace state={{ origin: EVENT_ORIGINS.LINK }} />

  const back = { from: `/events/${id}` }
  return (
    <div className="public-event">
      <header className="public-event__header">
        <span className="public-event__brand">
          <img src={logo} alt="" className="public-event__logo" />
          Asaltamontes Female
        </span>
        <Link to="/login" state={back} className="public-event__login">{t('publicEvent.haveAccount')}</Link>
      </header>
      <p className="public-event__promise">{t('publicEvent.promise')}</p>
      {failure === 'missing' ? (
        <EmptyState
          title={t('publicEvent.missing')}
          description={t('publicEvent.missingText')}
          action={<Link to="/access" className="public-event__go public-event__go--padded">{t('publicEvent.goToApp')}</Link>}
        />
      ) : failure ? (
        <ConnectionNotice
          title={t('offline.event')}
          description={failure === 'server' ? t('publicEvent.serverError') : undefined}
          onRetry={retry}
        />
      ) : event ? (
        <>
          <EventCard event={{ ...event, hostedByCommunity: Boolean(event.communityName), communityVerified: true }} asLink={false} />
          <Link to={`/register?evento=${encodeURIComponent(id)}`} state={back} className="public-event__go">{t('events.action.join')}</Link>
        </>
      ) : (
        <Skeleton height="180px" />
      )}
    </div>
  )
}
