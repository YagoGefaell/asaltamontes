import { lazy, Suspense, useMemo, useState } from 'react'
import { useEventsInBounds } from '../hooks/useEventsInBounds.js'
import { useHomeArea } from '../hooks/useHomeArea.js'
import { MAP_EVENTS_LIMIT } from '../services/events.service.js'
import { frameFor } from '../utils/mapFraming.js'
import { EVENT_ORIGINS } from '../utils/eventOrigins.js'
import EventCard from './EventCard.jsx'
import EmptyState from '../../../shared/ui/EmptyState.jsx'
import Skeleton from '../../../shared/ui/Skeleton.jsx'
import Button from '../../../shared/forms/Button.jsx'
import './EventsMapSection.css'

// Leaflet only travels when she opens the map view
const EventsMapView = lazy(() => import('./EventsMapView.jsx'))

/**
 * Map view of the events list: searches the visible area with the same filters as the list, and lists below the map
 * the events of its pins (T111). The first answer frames the map once: on its events or, without any, on her zone
 * (utils/mapFraming.js). `filters` must be memoized.
 */
export default function EventsMapSection({ filters }) {
  const [bounds, setBounds] = useState(null)
  const { events, total, loading, loaded, error, refetch } = useEventsInBounds(bounds, filters)
  const pins = useMemo(() => events.filter((e) => e.latitude != null && e.longitude != null), [events])
  const home = useHomeArea()

  // undefined until decided; null = keep the default view. Decided once, while rendering (no effect needed):
  // on the first answer, waiting for her zone only when there is nothing to frame and her city is still being located
  const [framing, setFraming] = useState()
  if (framing === undefined && loaded && (pins.length > 0 || home !== undefined)) setFraming(frameFor(pins, home))

  let status = ''
  if (loading) status = 'Buscando quedadas…'
  else if (!error && bounds && loaded && total === 0) status = 'No hay quedadas en esta zona. Mueve el mapa para ver otras.'
  else if (!error && total > MAP_EVENTS_LIMIT) status = `Mostrando las ${pins.length} primeras de ${total}. Acerca el mapa para ver el resto.`

  return (
    <div className="events-map-section">
      <Suspense fallback={<Skeleton height="320px" />}>
        <EventsMapView events={pins} onBoundsChange={setBounds} framing={framing} />
      </Suspense>

      <p className="events-map-section__status" role="status">{status}</p>

      {error && (
        <EmptyState
          title="No se han podido cargar las quedadas"
          description={error}
          action={<Button variant="outline" onClick={refetch}>Reintentar</Button>}
        />
      )}

      {pins.length > 0 && (
        <ul className="events-map-section__list" aria-label="Quedadas del mapa">
          {pins.map((event) => (
            <li key={event.id}>
              <EventCard event={event} origin={EVENT_ORIGINS.MAP} />
            </li>
          ))}
        </ul>
      )}
    </div>
  )
}
