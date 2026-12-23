import { lazy, Suspense, useEffect, useRef, useState } from 'react'
import { Link, useLocation, useNavigate, useParams, useSearchParams } from 'react-router-dom'
import { useTranslation } from 'react-i18next'
import { FaRegMap } from 'react-icons/fa'
import { FiChevronDown } from 'react-icons/fi'
import { useAuth } from '../../features/auth/hooks/useAuth.js'
import { useEvent } from '../../features/events/hooks/useEvent.js'
import { useEventAttendance } from '../../features/events/hooks/useEventAttendance.js'
import {
  cancelEventRequest, cancelSeriesRequest, getEventAttendeesRequest, getEventRequest, publishEventRequest, setEventHostRequest,
} from '../../features/events/services/events.service.js'
import EventActionBar from '../../features/events/components/EventActionBar.jsx'
import DidYouGoCard from '../../features/events/components/DidYouGoCard.jsx'
import SeriesRow from '../../features/events/components/SeriesRow.jsx'
import WhoWentList from '../../features/events/components/WhoWentList.jsx'
import EventPhotos from '../../features/events/components/EventPhotos.jsx'
import { EventIcon, LevelBars } from '../../features/events/components/EventIcons.jsx'
import AddToCalendarButton from '../../features/events/components/AddToCalendarButton.jsx'
import EventChatButton from '../../features/events/components/EventChatButton.jsx'
import ShareEventButton from '../../features/events/components/ShareEventButton.jsx'
import PublishedPanel from '../../features/events/components/PublishedPanel.jsx'
import LiveLabel from '../../features/events/components/LiveLabel.jsx'
import { EVENT_ORIGINS } from '../../features/events/utils/eventOrigins.js'
import {
  EVENT_LEVELS, EVENT_TERRAINS, directionsUrl, eventTypeLabel, formatDateBadge, formatDistance, formatDuration,
  formatEventDateTime, formatPaceRange, formatSoon, formatTime, formatViewerDateTime,
} from '../../features/events/utils/eventFormat.js'
import Avatar from '../../shared/ui/Avatar.jsx'
import EmptyState from '../../shared/ui/EmptyState.jsx'
import Skeleton from '../../shared/ui/Skeleton.jsx'
import Button from '../../shared/forms/Button.jsx'
import PageHeader from '../../shared/ui/PageHeader.jsx'
import FormError from '../../shared/forms/FormError.jsx'
import ReportMenu from '../../features/reports/components/ReportMenu.jsx'
import { reportPath } from '../../features/reports/utils/reportPath.js'
import { OverflowMenu, PopoverMenuItem } from '../../shared/ui/PopoverMenu.jsx'
import ConfirmSheet from '../../shared/ui/ConfirmSheet.jsx'
import Input from '../../shared/forms/Input.jsx'
import { communityPath } from '../../features/communities/utils/communityPath.js'
import CommunityName, { UserName, VerifiedBadge } from '../../shared/ui/VerifiedBadge.jsx'
import '../../features/events/components/EventActions.css'
import '../../features/events/components/EventCard.css'
import './EventDetail.css'
import LoadMore from '../../shared/ui/LoadMore'
import useBack from '../../shared/hooks/useBack'

// Leaflet only downloads when an event with coordinates is opened
const EventMap = lazy(() => import('../../features/events/components/EventMap.jsx'))

const ATTENDEES_PREVIEW = 5
const TERRAIN_ICONS = { ROAD: 'road', TRACK: 'track', TRAIL: 'mountain', MIXED: 'mixed' }

/** What a runner needs to know if she fits (A-1), each with its icon: distance, level, terrain and pace. */
function eventFacts(event, t) {
  const facts = []
  const distance = formatDistance(event.distanceKm, null)
  if (distance) {
    // The elevation in the small line, so «14,5 km» fits in its box at 360 px
    const label = event.elevationGainM ? `+${event.elevationGainM} m` : t('eventDetail.facts.distance')
    facts.push({ key: 'km', icon: <EventIcon name="route" />, value: distance, label })
  }
  if (EVENT_LEVELS[event.level]) facts.push({ key: 'level', icon: <LevelBars level={event.level} />, value: EVENT_LEVELS[event.level], label: t('eventDetail.facts.level') })
  if (EVENT_TERRAINS[event.terrain]) {
    facts.push({ key: 'terrain', icon: <EventIcon name={TERRAIN_ICONS[event.terrain]} />, value: EVENT_TERRAINS[event.terrain], label: t('eventDetail.facts.terrain') })
  }
  const pace = formatPaceRange(event.paceMinSPerKm, event.paceMaxSPerKm)
  if (pace) facts.push({ key: 'pace', icon: <EventIcon name="clock" />, value: pace.replace(/ ?min\/km$/, ''), label: 'min/km' })
  return facts
}

/**
 * «Qué saber» (T87, D-067.1): what someone who comes for the first time wants to know before going. The duration is
 * already in the line under the date.
 */
function PracticalInfo({ event }) {
  const { t } = useTranslation()
  const items = [
    event.whatToBring && { key: 'bring', label: t('eventForm.whatToBring'), value: event.whatToBring },
    event.hasStop && { key: 'stop', label: t('eventDetail.stop'), value: event.stopNote || t('eventDetail.hasStop') },
    event.regroupPoint && { key: 'regroup', label: t('eventForm.regroup'), value: event.regroupPoint },
  ].filter(Boolean)
  if (!event.meetingPointPhotoUrl && items.length === 0) return null
  return (
    <section className="event-detail__section" aria-labelledby="event-know-title">
      <h2 id="event-know-title" className="event-detail__section-title">{t('eventDetail.know')}</h2>
      {event.meetingPointPhotoUrl && (
        <img className="event-detail__point-photo" src={event.meetingPointPhotoUrl} alt={t('eventForm.photo')} loading="lazy" />
      )}
      {items.length > 0 && (
        <dl className="event-know">
          {items.map((item) => (
            <div key={item.key} className="event-know__item">
              <dt>{item.label}</dt>
              <dd>{item.value}</dd>
            </div>
          ))}
        </dl>
      )}
    </section>
  )
}

function Attendees({ event, count, refreshKey, canChooseHost, onHostChanged }) {
  const { t } = useTranslation()
  const eventId = event.id
  const [people, setPeople] = useState([])
  const [hasMore, setHasMore] = useState(false)
  const [page, setPage] = useState(0)
  const [expanded, setExpanded] = useState(false)
  const [loadingMore, setLoadingMore] = useState(false)
  const [loadMoreFailed, setLoadMoreFailed] = useState(false)
  const [hostError, setHostError] = useState('')
  // BUG-195: each reload from the first page starts a new generation; a «Cargar más» from an older one is dropped
  const requestRef = useRef(0)

  // Reload from the first page when the attendance changes (she joined or left)
  useEffect(() => {
    const requestId = ++requestRef.current
    setLoadingMore(false)
    setLoadMoreFailed(false)
    getEventAttendeesRequest(eventId, { status: 'GOING', page: 0 })
      .then((result) => {
        if (requestId !== requestRef.current) return
        setPeople(result.items)
        setHasMore(result.hasMore)
        setPage(0)
      })
      .catch(() => {})
  }, [eventId, refreshKey])

  const loadMore = async () => {
    if (loadingMore) return
    const requestId = requestRef.current
    setLoadingMore(true)
    setLoadMoreFailed(false)
    try {
      const result = await getEventAttendeesRequest(eventId, { status: 'GOING', page: page + 1 })
      if (requestId !== requestRef.current) return
      // Someone leaving between pages shifts the offset: one row per person
      setPeople((prev) => {
        const seen = new Set(prev.map((person) => person.username))
        return [...prev, ...result.items.filter((person) => !seen.has(person.username))]
      })
      setHasMore(result.hasMore)
      setPage(result.page)
    } catch {
      if (requestId === requestRef.current) setLoadMoreFailed(true)
    } finally {
      if (requestId === requestRef.current) setLoadingMore(false)
    }
  }

  // T87: reversible, so at once and without confirming
  const chooseHost = async (username) => {
    setHostError('')
    try {
      onHostChanged(await setEventHostRequest(eventId, username))
    } catch (err) {
      setHostError(err.message)
    }
  }

  if (count === 0) return <p className="event-detail__muted">{t('eventDetail.nobody')}</p>

  if (!expanded) {
    return (
      <div className="event-detail__stack-row">
        <span className="event-detail__stack" aria-hidden="true">
          {people.slice(0, ATTENDEES_PREVIEW).map((person) => (
            <Avatar key={person.username} src={person.profilePictureUrl} name={person.fullName || person.username} size="sm" className="event-detail__stack-avatar" />
          ))}
        </span>
        <Button variant="ghost" onClick={() => setExpanded(true)} aria-label={t('eventDetail.seeAllLabel', { count })}>{t('eventDetail.seeAll')}</Button>
      </div>
    )
  }
  return (
    <>
      <ul className="event-detail__attendees">
        {people.map((person) => {
          const name = person.fullName || person.username
          const isHost = person.username === event.hostUsername
          return (
            <li key={person.username} className="event-detail__attendee-row">
              <Link to={`/users/${person.username}`} className="event-detail__attendee">
                <Avatar src={person.profilePictureUrl} name={name} size="sm" />
                <span>{name}</span>
              </Link>
              {isHost && <span className="event-detail__tag">{t('eventDetail.host')}</span>}
              {/* T87 (D-067.2): only with a session, as this whole list */}
              {person.firstTime && <span className="event-detail__tag">{t('eventDetail.firstTime')}</span>}
              {canChooseHost && (
                <OverflowMenu buttonClassName="event-detail__attendee-more" label={t('eventDetail.optionsOf', { name })} menuLabel={name}>
                  {isHost ? (
                    <PopoverMenuItem onClick={() => chooseHost(null)}>{t('eventDetail.removeHost')}</PopoverMenuItem>
                  ) : (
                    <PopoverMenuItem onClick={() => chooseHost(person.username)}>{t('eventDetail.makeHost')}</PopoverMenuItem>
                  )}
                </OverflowMenu>
              )}
            </li>
          )
        })}
      </ul>
      <FormError message={hostError} />
      <FormError message={loadMoreFailed ? t('events.whoWent.moreError') : ''} />
      <LoadMore hasMore={hasMore} loading={loadingMore} onLoadMore={loadMore} label={loadMoreFailed ? t('offline.retry') : undefined} />
      <Button variant="ghost" onClick={() => setExpanded(false)}>{t('eventDetail.seeLess')}</Button>
    </>
  )
}

/**
 * T124 (Yago's review): the title once, at the top of the content, on one line. When it is cut, tapping it shows it
 * whole and tapping again folds it. Whether it is cut is measured (not counted in letters), folded, on every resize.
 */
function EventTitle({ title }) {
  const [node, setNode] = useState(null)
  const [cut, setCut] = useState(false)
  const [open, setOpen] = useState(false)
  useEffect(() => {
    if (!node || open) return undefined
    const check = () => setCut(node.scrollWidth > node.clientWidth)
    check()
    if (typeof ResizeObserver === 'undefined') {
      window.addEventListener('resize', check)
      return () => window.removeEventListener('resize', check)
    }
    const observer = new ResizeObserver(check)
    observer.observe(node)
    return () => observer.disconnect()
  }, [node, open, title])
  const text = <span ref={setNode} className="event-detail__title-text">{title}</span>
  return (
    <h1 className={open ? 'event-detail__title event-detail__title--open' : 'event-detail__title'}>
      {cut || open ? (
        <button type="button" className="event-detail__title-toggle" aria-expanded={open} onClick={() => setOpen((o) => !o)}>
          {text}
          <FiChevronDown className="event-detail__title-chevron" aria-hidden="true" />
        </button>
      ) : text}
    </h1>
  )
}

export default function EventDetail() {
  const { t } = useTranslation()
  const { id } = useParams()
  const navigate = useNavigate()
  const goBack = useBack('/events')
  const { currentUser } = useAuth()
  const location = useLocation()
  // T80c: from the 24 h reminder of an occurrence ('ask' tapped, 'skip' its «Esta semana no puedo» button)
  const [searchParams] = useSearchParams()
  const week = searchParams.get('week')
  // T69a: where she came from (the link's router state), measured on the first load and with her «Voy»; OTHER without one
  const [origin] = useState(() => location.state?.origin || EVENT_ORIGINS.OTHER)
  const { event, setEvent, loading, error, offline, refetch } = useEvent(id, { origin })
  // T64a (UX-8): right after publishing, the final card and «Compartir por WhatsApp» on top. Only that first time: the
  // mark is taken out of the history entry, so going back to it or reloading shows the plain event
  const [justPublished] = useState(() => Boolean(location.state?.published))
  useEffect(() => {
    if (location.state?.published) navigate(location.pathname, { replace: true, state: null })
  }, [location.state, location.pathname, navigate])
  const [attendError, setAttendError] = useState('')
  const [actionError, setActionError] = useState('')
  // What «Cancelar» confirms: 'event' or (T80b) 'series'
  const [confirmingCancel, setConfirmingCancel] = useState(null)
  const [cancelReason, setCancelReason] = useState('')
  const [cancelling, setCancelling] = useState(false)
  const [publishing, setPublishing] = useState(false)
  const [publishError, setPublishError] = useState('')
  const [cancelError, setCancelError] = useState('')
  const username = currentUser?.username
  const myStatus = event?.myStatus
  const { pending, join, leave, maybe } = useEventAttendance(event, setEvent, { onError: setAttendError, origin })
  const attend = (action) => () => {
    setAttendError('')
    return action()
  }

  if (loading) {
    return (
      <div className="event-detail event-detail--loading">
        <Skeleton height="2rem" />
        <Skeleton height="6rem" />
        <Skeleton height="220px" />
      </div>
    )
  }

  if (error || !event) {
    return (
      <div className="event-detail">
        {/* The connection notice (T127) keeps its second button, «Ver quedadas» */}
        <EmptyState
          title={t('offline.event')}
          description={offline ? t('offline.description') : error || t('eventDetail.notFound')}
          action={
            <>
              <Button variant="outline" onClick={refetch}>{t('offline.retry')}</Button>
              <Button variant="ghost" onClick={() => navigate('/events')}>{t('eventDetail.seeEvents')}</Button>
            </>
          }
        />
      </div>
    )
  }

  const canEditEvent = event.canEdit && event.status !== 'CANCELLED'
  const canCancel = event.canEdit && event.status !== 'CANCELLED' && event.status !== 'FINISHED'
  // T80b: the whole series, from any of its occurrences, while it goes on
  const canCancelSeries = event.canEdit && Boolean(event.series?.active)
  const cancellingSeries = confirmingCancel === 'series'
  const closeCancel = () => {
    if (cancelling) return
    setConfirmingCancel(null)
    setCancelError('')
  }
  const confirmCancel = async () => {
    setCancelling(true)
    setCancelError('')
    try {
      setEvent(await (cancellingSeries ? cancelSeriesRequest : cancelEventRequest)(event.id, cancelReason))
      setConfirmingCancel(null)
      setCancelReason('')
    } catch (err) {
      setCancelError(err.message)
    } finally {
      setCancelling(false)
    }
  }

  // T57b: a draft only its organizer sees; publishing says what is missing (422)
  const publish = async () => {
    setPublishing(true)
    setPublishError('')
    try {
      setEvent(await publishEventRequest(event.id))
    } catch (err) {
      setPublishError(err.message)
    } finally {
      setPublishing(false)
    }
  }

  const hasPoint = event.latitude != null && event.longitude != null
  const viewerTime = formatViewerDateTime(event.startsAt, event.timezone)
  const isOrganizer = Boolean(username) && event.organizerUsername === username
  const badge = formatDateBadge(event.startsAt, event.timezone)
  const soon = formatSoon(event.startsAt, event.timezone)
  // issue 469: inline after «Quedada de …», instead of a separate «Eres la organizadora» pill
  const organizes = isOrganizer && <span className="event-detail__organizes"> · {t('events.card.organizing')}</span>
  const barShown = !isOrganizer &&!['DRAFT', 'CANCELLED', 'FINISHED'].includes(event.status)
  const facts = eventFacts(event, t)
  // T87: the organizer (or whoever can edit it) chooses the host while it can still change
  const canChooseHost = event.canEdit && !['CANCELLED', 'FINISHED'].includes(event.status)

  return (
    <div className={barShown ? 'event-detail event-detail--with-bar' : 'event-detail'}>
      <PageHeader
        onBack={goBack}
        backLabel={t('eventDetail.back')}
        actions={(
          <>
            {canEditEvent || canCancel || canCancelSeries || isOrganizer ? (
              <OverflowMenu menuLabel={t('eventDetail.menu')}>
                {canEditEvent && (
                  <PopoverMenuItem onClick={() => navigate(`/events/${event.id}/edit`)}>{t('eventDetail.edit')}</PopoverMenuItem>
                )}
                {/* T64b: a new one with everything but the date, also from a past or cancelled one */}
                {isOrganizer && (
                  <PopoverMenuItem onClick={() => navigate(`/events/new?duplicate=${encodeURIComponent(event.id)}`)}>{t('eventDetail.duplicate')}</PopoverMenuItem>
                )}
                {!isOrganizer && (
                  <PopoverMenuItem onClick={() => navigate(reportPath('EVENT', event.id))}>{t('eventDetail.report')}</PopoverMenuItem>
                )}
                {canCancel && (
                  <PopoverMenuItem danger onClick={() => setConfirmingCancel('event')}>{t('eventDetail.cancel')}</PopoverMenuItem>
                )}
                {canCancelSeries && (
                  <PopoverMenuItem danger onClick={() => setConfirmingCancel('series')}>{t('eventDetail.cancelSeries')}</PopoverMenuItem>
                )}
              </OverflowMenu>
            ) : (
              !isOrganizer && <ReportMenu menuTitle={t('eventDetail.menu')} actionLabel={t('eventDetail.report')} targetType="EVENT" target={event.id} />
            )}
          </>
        )}
      >
        {/* T124 (Yago's review): no title up here, it is the first thing in the content; this keeps the actions right */}
        <span />
      </PageHeader>

      {event.imageUrl && <img className="event-detail__cover" src={event.imageUrl} alt="" />}

      <div className="event-detail__content">
        <EventTitle key={event.id} title={event.title} />
        {justPublished && event.status === 'SCHEDULED' && <PublishedPanel event={event} />}

        {event.status === 'DRAFT' && (
          <div className="event-detail__draft" role="status">
            <p>{t('eventDetail.draft')}</p>
            {event.canEdit && isOrganizer && (
              <Button onClick={publish} loading={publishing} disabled={publishing}>{t('eventForm.publish')}</Button>
            )}
            <FormError message={publishError} />
          </div>
        )}

        {event.status === 'CANCELLED' && (
          <p className="event-detail__cancelled" role="status">
            {event.cancelReason ? t('eventDetail.cancelledReason', { reason: event.cancelReason }) : t('eventDetail.cancelled')}
          </p>
        )}

        {event.inProgress && (
          <p className="event-detail__live" role="status">
            <LiveLabel />{event.endsAt ? ` · ${t('eventDetail.endsAt', { time: formatTime(event.endsAt, event.timezone) })}` : ''}
          </p>
        )}

        {/* A-1: type, date with weekday (and year when it is not this one), time; A-2: who organizes */}
        <section className="event-hero">
          <div className="event-hero__date" aria-hidden="true">
            <span className="event-hero__month">{badge.month}</span>
            <span className="event-hero__day">{badge.day}</span>
            <span className="event-hero__weekday">{badge.weekday}</span>
            {badge.year && <span className="event-hero__year">{badge.year}</span>}
          </div>
          <div className="event-hero__text">
            {soon && <p className="event-hero__soon">{soon}</p>}
            <p className="event-detail__when">{formatEventDateTime(event.startsAt, event.timezone)}</p>
            {viewerTime && <p className="event-detail__viewer-time">{t('eventDetail.yourTime', { time: viewerTime })}</p>}
            <p className="event-detail__muted">
              {[eventTypeLabel(event), formatDuration(event.durationMin)].filter(Boolean).join(' · ')}
            </p>
          </div>
        </section>
        <p className="event-detail__by">
          {event.hostedByCommunity && event.communityName ? (
            <span>{t('events.card.by')} <Link to={communityPath({ slug: event.communitySlug, name: event.communityName })}><CommunityName name={event.communityName} verified={event.communityVerified} /></Link>{organizes}</span>
          ) : (
            <span>{t('events.card.by')} <Link to={`/users/${event.organizerUsername}`}><UserName name={event.organizerFullName || event.organizerUsername} verified={event.organizerVerified} className="event-detail__by-user" /></Link>{organizes}</span>
          )}
          {/* T61 (D-056): who can see it, and so its exact point */}
          {event.visibility === 'COMMUNITY' && event.communityName && (
            <span className="event-detail__organizer-label">{t('eventDetail.onlyMembers', { community: event.communityName })}</span>
          )}
          {/* T72 (D-059) */}
          {event.visibility === 'FRIENDS' && <span className="event-detail__organizer-label">{t('eventDetail.onlyFriends')}</span>}
          {event.visibility === 'FOLLOWERS' && <span className="event-detail__organizer-label">{t('eventDetail.onlyFollowers')}</span>}
        </p>
        {/* T80b (D-065): «Se repite cada martes» and «Apuntarme a todas» */}
        <SeriesRow event={event} isOrganizer={isOrganizer} week={week} onChange={setEvent} onGone={() => navigate('/events')} onError={setActionError} />
        {/* T87 (D-067.1): the host, so a newcomer knows whom to look for. Never on the public page (D-067.2) */}
        {event.hostUsername && (
          <p className="event-detail__host">
            <Link to={`/users/${event.hostUsername}`} className="event-detail__host-link">
              <Avatar src={event.hostPictureUrl} name={event.hostFullName || event.hostUsername} size="sm" />
              <span>{event.hostFullName || event.hostUsername}</span>
            </Link>
            <span className="event-detail__tag">{t('eventDetail.host')}</span>
          </p>
        )}
        {/* T79b (D-063): once it is over, those who were going say whether they went */}
        <DidYouGoCard event={event} onAnswered={setEvent} />
        {!event.hostedByCommunity && event.communityName && (
          <p className="event-detail__muted">
            {t('eventDetail.in')} <Link to={communityPath({ slug: event.communitySlug, name: event.communityName })}>{event.communityName}</Link>
            {event.communityVerified && <> <VerifiedBadge /></>}
          </p>
        )}

        {facts.length > 0 && (
          <ul className="event-facts" aria-label={t('eventDetail.facts.label')}>
            {facts.map((fact) => (
              <li key={fact.key} className="event-fact">
                {fact.icon}
                <span><b>{fact.value}</b>{fact.label}</span>
              </li>
            ))}
          </ul>
        )}
        {/* T87: «Bienvenidas principiantes» and «Nadie se queda atrás» highlighted together, for whoever is unsure whether
            she fits */}
        {(event.level === 'BEGINNER' || event.noOneLeftBehind) && (
          <div className="event-nobody">
            {event.level === 'BEGINNER' && (
              <div className="event-nobody__row">
                <EventIcon name="flag" />
                <div>
                  <p className="event-nobody__title">{t('eventDetail.beginners')}</p>
                  <p>{t('eventDetail.beginnersHint')}</p>
                </div>
              </div>
            )}
            {event.noOneLeftBehind && (
              <div className="event-nobody__row">
                <EventIcon name="heart" />
                <div>
                  <p className="event-nobody__title">{t('eventForm.noOneLeftBehind')}</p>
                  <p>{t('eventForm.noOneLeftBehindHint')}</p>
                </div>
              </div>
            )}
          </div>
        )}

        {/* A-3: the exact point for whoever can see the event (D-056) */}
        <section className="event-detail__section">
          <h2 className="event-detail__section-title">{t('eventDetail.where')}</h2>
          {hasPoint && (
            <Suspense fallback={<Skeleton height="220px" />}>
              <EventMap latitude={event.latitude} longitude={event.longitude} label={event.meetingPointName} />
            </Suspense>
          )}
          <p className="event-detail__where">
            {[event.meetingPointName, event.city].filter(Boolean).join(' · ') || t('eventDetail.toConfirm')}
          </p>
        </section>

        <PracticalInfo event={event} />

        <section className="event-detail__section">
          <div className="event-detail__section-head">
            {/* No «Van X de Y» (Yago, T80c review): the avatars and «Ver todas» say who goes */}
            {/* T124: no «0 fueron» */}
            {event.attendedCount != null ? (
              event.attendedCount > 0 && (
                <span className="event-detail__muted">{t('eventDetail.went', { count: event.attendedCount })}</span>
              )
            ) : (
              event.maybeCount > 0 && <span className="event-detail__muted">{t('eventDetail.maybe', { count: event.maybeCount })}</span>
            )}
          </div>
          {event.waitlistCount > 0 && <p className="event-detail__muted">{t('eventDetail.waitlist', { count: event.waitlistCount })}</p>}
          <Attendees
            event={event}
            count={event.attendeeCount}
            refreshKey={`${event.myStatus}-${event.attendeeCount}`}
            canChooseHost={canChooseHost}
            onHostChanged={setEvent}
          />
        </section>

        {/* «N fueron» follows her marks without reloading the page */}
        <WhoWentList event={event} onChanged={() => getEventRequest(event.id).then(setEvent).catch(() => {})} />

        {/* T89b (P5): her photos and the «Recuerdo» card, once she went */}
        <EventPhotos event={event} />

        {event.description && (
          <section className="event-detail__section">
            <h2 className="event-detail__section-title">{t('eventDetail.about')}</h2>
            <p className="event-detail__description">{event.description}</p>
          </section>
        )}

        {/* A-5: the chat as soon as she goes; A-8: calendar and share */}
        <div className="event-detail__actions" role="group" aria-label={t('eventDetail.actions')}>
          {myStatus === 'GOING' && <EventChatButton event={event} onError={setActionError} />}
          <AddToCalendarButton event={event} onError={setActionError} />
          <ShareEventButton event={event} onError={setActionError} />
          {hasPoint && (
            <a className="event-action" href={directionsUrl(event.latitude, event.longitude)} target="_blank" rel="noopener noreferrer">
              <FaRegMap aria-hidden="true" />
              <span>{t('eventDetail.directions')}</span>
            </a>
          )}
        </div>
        <FormError message={actionError} />
        <FormError message={attendError} />
      </div>

      <EventActionBar
        event={event}
        isOrganizer={isOrganizer}
        pending={pending}
        onJoin={attend(join)}
        onMaybe={attend(maybe)}
        onLeave={attend(leave)}
      />

      <ConfirmSheet
        open={Boolean(confirmingCancel)}
        title={cancellingSeries ? t('eventDetail.cancelSeries') : t('eventDetail.cancel')}
        message={cancellingSeries ? t('eventDetail.cancelSeriesText') : t('eventDetail.cancelText')}
        confirmLabel={cancellingSeries ? t('eventDetail.cancelSeries') : t('eventDetail.cancel')}
        cancelLabel={t('events.back')}
        destructive
        loading={cancelling}
        error={cancelError}
        onConfirm={confirmCancel}
        onCancel={closeCancel}
      >
        <Input
          as="textarea"
          label={t('eventDetail.reason')}
          rows={3}
          maxLength={500}
          value={cancelReason}
          onChange={(e) => setCancelReason(e.target.value)}
          placeholder={t('eventDetail.reasonPlaceholder')}
        />
      </ConfirmSheet>
    </div>
  )
}
