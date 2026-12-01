import { memo, useEffect } from 'react'
import { Circle, MapContainer, TileLayer, Marker, Popup, useMap, useMapEvents } from 'react-leaflet'
import { Link } from 'react-router-dom'
import 'leaflet/dist/leaflet.css'
import { DEFAULT_CENTER, DEFAULT_ZOOM, myEventIcon, OSM_ATTRIBUTION, OSM_TILES, otherEventIcon, ZONE_STYLE } from './mapSetup.js'
import { formatEventDateTime, formatPlaces, isMine } from '../utils/eventFormat.js'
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

function EventPopup({ id, title, startsAt, timezone, attendeeCount, capacity }) {
  return (
    <Popup>
      <Link to={`/events/${id}`} className="events-map-popup">
        <strong>{title}</strong>
        <span>{formatEventDateTime(startsAt, timezone)}</span>
        <span>{formatPlaces(attendeeCount, capacity)}</span>
      </Link>
    </Popup>
  )
}

/**
 * The zone of an event (T61). Memoized on plain values: a Popup inside a Circle that re-renders on every search of the
 * visible area (each move of the map) sent react-leaflet into an endless update loop.
 */
const Zone = memo(function Zone({ latitude, longitude, radius, ...popup }) {
  return (
    <Circle center={[latitude, longitude]} radius={radius} pathOptions={ZONE_STYLE}>
      <EventPopup {...popup} />
    </Circle>
  )
})

/** Map of the events: one pin per event (`events` all have coordinates), hers in turquoise (T56b). Loaded lazily (React.lazy) with Leaflet. */
export default function EventsMapView({ events, onBoundsChange }) {
  const { currentUser } = useAuth() ?? {}
  const username = currentUser?.username
  return (
    <MapContainer center={DEFAULT_CENTER} zoom={DEFAULT_ZOOM} scrollWheelZoom={false} className="event-map event-map--list">
      <TileLayer attribution={OSM_ATTRIBUTION} url={OSM_TILES} />
      <BoundsReporter onBoundsChange={onBoundsChange} />
      {events.map((event) => {
        // T61: only the zone of an event whose exact point she cannot see yet
        if (event.approxRadiusM) {
          return (
            <Zone
              key={event.id} id={event.id} latitude={event.latitude} longitude={event.longitude} radius={event.approxRadiusM}
              title={event.title} startsAt={event.startsAt} timezone={event.timezone}
              attendeeCount={event.attendeeCount} capacity={event.capacity}
            />
          )
        }
        return (
          <Marker
            key={event.id}
            position={[event.latitude, event.longitude]}
            icon={isMine(event, username) ? myEventIcon : otherEventIcon}
            // Hers on top when pins overlap (T56b)
            zIndexOffset={isMine(event, username) ? 1000 : 0}
          >
            <EventPopup {...event} />
          </Marker>
        )
      })}
    </MapContainer>
  )
}
