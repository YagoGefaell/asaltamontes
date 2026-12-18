import { useCallback, useMemo } from 'react'
import { useEvents } from '../hooks/useEvents.js'
import EventCard from './EventCard.jsx'
import EventDayTitle from './EventDayTitle.jsx'
import { EVENT_ORIGINS } from '../utils/eventOrigins.js'
import { bucketByDay, madridDayKey } from '../utils/calendar.js'
import EmptyState from '../../../shared/ui/EmptyState.jsx'
import EmptyNote from '../../../shared/ui/EmptyNote.jsx'
import Skeleton from '../../../shared/ui/Skeleton.jsx'
import LoadMore from '../../../shared/ui/LoadMore.jsx'
import Button from '../../../shared/forms/Button.jsx'
import './EventsList.css'

// Every upcoming event (and the ones in progress), like the calendar and the map: no filter (T56b)
const UPCOMING = {}

/**
 * The upcoming events by day, «Hoy · …» / «Mañana · …» over each day (T110): the first one in sight when /events opens.
 * `now` is for tests.
 */
export default function EventsList({ now }) {
  const today = madridDayKey(now ?? new Date())
  const { events, setEvents, loading, loadingMore, hasMore, loadMore, error, refetch } = useEvents(UPCOMING)
  const days = useMemo(() => Object.entries(bucketByDay(events)), [events])

  const replaceEvent = useCallback(
    (updated) => setEvents((prev) => prev.map((e) => (e.id === updated.id ? { ...e, ...updated } : e))),
    [setEvents],
  )

  return (
    <div className="events-list">
      {loading && [0, 1, 2].map((i) => <Skeleton key={i} height="104px" />)}

      {!loading && error && (
        <EmptyState
          title="No se han podido cargar las quedadas"
          description={error}
          action={<Button variant="outline" onClick={refetch}>Reintentar</Button>}
        />
      )}

      {!loading && !error && events.length === 0 && (
        <EmptyNote className="events-list__empty" text="Aún no hay quedadas." actionLabel="Crea la primera" to="/events/new" />
      )}

      {!loading && days.map(([dayKey, dayEvents]) => (
        <section key={dayKey} className="events-list__day" aria-labelledby={`events-day-${dayKey}`}>
          <EventDayTitle as="h2" id={`events-day-${dayKey}`} dayKey={dayKey} today={today} />
          {dayEvents.map((event) => (
            <EventCard key={event.id} event={event} grouped onChange={replaceEvent} origin={EVENT_ORIGINS.EVENTS} />
          ))}
        </section>
      ))}

      {!loading && <LoadMore hasMore={hasMore} loading={loadingMore} onLoadMore={loadMore} />}
    </div>
  )
}
