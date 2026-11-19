import { useCallback, useMemo, useState } from 'react'
import { Link } from 'react-router-dom'
import { FiCalendar, FiList, FiMap, FiPlus } from 'react-icons/fi'
import { useEvents } from '../../features/events/hooks/useEvents.js'
import EventCard from '../../features/events/components/EventCard.jsx'
import EventsCalendar from '../../features/events/components/EventsCalendar.jsx'
import EventsMapSection from '../../features/events/components/EventsMapSection.jsx'
import { groupEventsByDay } from '../../features/events/utils/eventFormat.js'
import EmptyState from '../../shared/ui/EmptyState.jsx'
import Skeleton from '../../shared/ui/Skeleton.jsx'
import PageHeader from '../../shared/ui/PageHeader.jsx'
import Tabs from '../../shared/ui/Tabs.jsx'
import Button from '../../shared/forms/Button.jsx'
import './Events.css'
import LoadMore from '../../shared/ui/LoadMore'

const SCOPES = [
  { id: 'all', label: 'Todas' },
  { id: 'mine', label: 'Mías' },
]
const VIEWS = [
  { id: 'list', label: 'Ver lista', icon: <FiList aria-hidden="true" /> },
  { id: 'calendar', label: 'Ver calendario', icon: <FiCalendar aria-hidden="true" /> },
  { id: 'map', label: 'Ver mapa', icon: <FiMap aria-hidden="true" /> },
]
const SCOPE_KEY = 'events.scope'
const RECENT_DAYS = 30

// «Todas | Mías» is remembered for the session only (T51a)
function readScope() {
  try {
    return sessionStorage.getItem(SCOPE_KEY) === 'mine' ? 'mine' : 'all'
  } catch {
    return 'all'
  }
}

function saveScope(scope) {
  try {
    sessionStorage.setItem(SCOPE_KEY, scope)
  } catch {
    // no storage (private window): the choice just does not survive a reload
  }
}

export default function Events() {
  const [scope, setScope] = useState(readScope)
  const [view, setView] = useState('list')
  const [showPast, setShowPast] = useState(false)
  const mapView = view === 'map'
  const listView = view === 'list'
  const mine = scope === 'mine'

  const queryFilters = useMemo(() => ({ mine }), [mine])
  const { events, setEvents, loading, loadingMore, hasMore, loadMore, error, refetch } = useEvents(queryFilters, listView)

  // «Anteriores» (only hers): what ended in the last days, so she can go back to its chat or photos. Asked only on demand.
  const pastFilters = useMemo(() => {
    const now = new Date()
    const from = new Date(now.getTime() - RECENT_DAYS * 24 * 3600 * 1000)
    return { mine: true, from: from.toISOString(), to: now.toISOString() }
  }, [showPast]) // eslint-disable-line react-hooks/exhaustive-deps
  const past = useEvents(pastFilters, mine && showPast && listView)
  const pastEvents = useMemo(() => {
    const upcoming = new Set(events.map((e) => e.id))
    return past.events
      .filter((e) => !e.inProgress && !upcoming.has(e.id))
      .sort((a, b) => new Date(b.startsAt) - new Date(a.startsAt))
  }, [past.events, events])

  const sections = useMemo(() => groupEventsByDay(events), [events])

  const chooseScope = (next) => {
    setScope(next)
    saveScope(next)
    setShowPast(false)
  }

  const replaceEvent = useCallback(
    (updated) => setEvents((prev) => prev.map((e) => (e.id === updated.id ? { ...e, ...updated } : e))),
    [setEvents],
  )

  return (
    <div className="events-page">
      <PageHeader
        title="Quedadas"
        actions={
          <>
            {VIEWS.map(({ id, label, icon }) => (
              <button
                key={id}
                type="button"
                aria-label={label}
                aria-pressed={view === id}
                className={view === id ? 'events-page__view events-page__view--active' : 'events-page__view'}
                onClick={() => setView(id)}
              >
                {icon}
              </button>
            ))}
            <Link to="/events/new" aria-label="Crear quedada" title="Crear quedada"><FiPlus aria-hidden="true" /></Link>
          </>
        }
      />

      <Tabs tabs={SCOPES} value={scope} onChange={chooseScope} label="Qué quedadas ver" idPrefix="events-scope" className="events-page__scope" />

      {mapView && <EventsMapSection filters={queryFilters} />}

      {view === 'calendar' && <EventsCalendar mine={mine} />}

      {listView && <div className="events-list">
        {loading && [0, 1, 2].map((i) => <Skeleton key={i} height="104px" />)}

        {!loading && error && (
          <EmptyState
            title="No se han podido cargar las quedadas"
            description={error}
            action={<Button variant="outline" onClick={refetch}>Reintentar</Button>}
          />
        )}

        {!loading && !error && events.length === 0 && (
          <EmptyState
            title={mine ? 'Aún no tienes quedadas' : 'Aún no hay quedadas'}
            description={mine ? 'Las que organices o a las que te apuntes aparecerán aquí.' : 'Cuando se organice alguna, aparecerá aquí.'}
          />
        )}

        {!loading && sections.map((section) => (
          <section key={section.key} className="events-list__section" aria-labelledby={`events-day-${section.key}`}>
            <h2 id={`events-day-${section.key}`} className="events-list__day">{section.label}</h2>
            {section.events.map((event) => (
              <EventCard key={event.id} event={event} grouped onChange={(updated) => replaceEvent(updated)} />
            ))}
          </section>
        ))}

        {!loading && <LoadMore hasMore={hasMore} loading={loadingMore} onLoadMore={loadMore} />}

        {!loading && !error && mine && !showPast && (
          <Button variant="outline" onClick={() => setShowPast(true)}>Ver anteriores</Button>
        )}

        {mine && showPast && (
          <section className="events-list__section" aria-labelledby="events-past">
            <h2 id="events-past" className="events-list__day">Anteriores</h2>
            {past.loading && <Skeleton height="104px" />}
            {past.error && <p role="alert" className="events-list__day">{past.error}</p>}
            {!past.loading && !past.error && pastEvents.length === 0 && (
              <p className="events-list__day">No has ido a ninguna quedada en los últimos {RECENT_DAYS} días.</p>
            )}
            {pastEvents.map((event) => <EventCard key={event.id} event={event} grouped />)}
            {!past.loading && <LoadMore hasMore={past.hasMore} loading={past.loadingMore} onLoadMore={past.loadMore} />}
          </section>
        )}
      </div>}
    </div>
  )
}
