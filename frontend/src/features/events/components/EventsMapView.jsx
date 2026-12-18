import { useEffect } from 'react'
import { MapContainer, TileLayer, Marker, Popup, useMap, useMapEvents } from 'react-leaflet'
import { Link } from 'react-router-dom'
import 'leaflet/dist/leaflet.css'
import { DEFAULT_CENTER, DEFAULT_ZOOM, myEventIcon, OSM_ATTRIBUTION, OSM_TILES, otherEventIcon } from './mapSetup.js'
import { formatEventDateTime, formatPlaces, isMine } from '../utils/eventFormat.js'
import { EVENT_ORIGINS, originState } from '../utils/eventOrigins.js'
import { useAuth } from '../../auth/hooks/useAuth.js'
import { toBounds } from '../services/events.service.js'
import './EventMap.css'

function visibleArea(map) {
  const b = map.getBounds()
  return toBounds({ south: b.getSouth(), west: b.getWest(), north: b.getNorth(), east: b.getEast() })
}

/** Tells the page which area is visible: once the map is ready and every time it stops moving. */
function BoundsReporter({ onBoundsChange }) {
  const map = useMap()
  useMapEvents({ moveend: (e) => onBoundsChange(visibleArea(e.target)) })
  // The map starts in its default view and does not move by itself: report that first area
  useEffect(() => {
    onBoundsChange(visibleArea(map))
  }, [map, onBoundsChange])
  return null
}

/**
 * Moves the map once to its first framing (T111, utils/mapFraming.js): the box of the events or her zone. The move
 * ends in a `moveend`, so the page searches the new area and the list below follows the pins.
 */
function Framer({ framing }) {
  const map = useMap()
  useEffect(() => {
    if (framing?.bounds) map.fitBounds(framing.bounds, { maxZoom: framing.maxZoom, padding: [32, 32], animate: false })
    else if (framing?.center) map.setView(framing.center, framing.zoom, { animate: false })
  }, [map, framing])
  return null
}

/** Map of the events: one pin per event (`events` all have coordinates), hers in turquoise (T56b). Loaded lazily (React.lazy) with Leaflet. */
export default function EventsMapView({ events, onBoundsChange, framing }) {
  const { currentUser } = useAuth() ?? {}
  const username = currentUser?.username
  return (
    <MapContainer center={DEFAULT_CENTER} zoom={DEFAULT_ZOOM} scrollWheelZoom={false} className="event-map event-map--list">
      <TileLayer attribution={OSM_ATTRIBUTION} url={OSM_TILES} />
      <BoundsReporter onBoundsChange={onBoundsChange} />
      <Framer framing={framing} />
      {events.map((event) => (
        <Marker
          key={event.id}
          position={[event.latitude, event.longitude]}
          icon={isMine(event, username) ? myEventIcon : otherEventIcon}
          alt={event.title}
          // Hers on top when pins overlap (T56b)
          zIndexOffset={isMine(event, username) ? 1000 : 0}
        >
          <Popup>
            <Link to={`/events/${event.id}`} state={originState(EVENT_ORIGINS.MAP)} className="events-map-popup">
              <strong>{event.title}</strong>
              <span>{formatEventDateTime(event.startsAt, event.timezone)}</span>
              <span>{formatPlaces(event.attendeeCount, event.capacity)}</span>
            </Link>
          </Popup>
        </Marker>
      ))}
    </MapContainer>
  )
}
