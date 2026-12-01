import { useState } from 'react'
import { Link } from 'react-router-dom'
import EventCard from './EventCard.jsx'
import Skeleton from '../../../shared/ui/Skeleton.jsx'
import { useUpcomingNear } from '../hooks/useUpcomingNear.js'
import { zoneAt } from '../services/places.service.js'
import { setHomeZoneRequest } from '../../users/services/users.service.js'
import { useAuth } from '../../auth/hooks/useAuth.js'
import './UpcomingNearStrip.css'

const canLocate = () => typeof window !== 'undefined' && window.isSecureContext && 'geolocation' in navigator

const LOCATE_ERRORS = {
  1: 'Has denegado el permiso de ubicación. Puedes escribir tu zona en Editar perfil.',
  default: 'No se ha podido saber tu zona. Puedes escribirla en Editar perfil.',
}

function currentPosition() {
  return new Promise((resolve, reject) => {
    // The city is all we need: a coarse, recent position is enough and answers sooner
    navigator.geolocation.getCurrentPosition(({ coords }) => resolve(coords), reject,
      { enableHighAccuracy: false, timeout: 10000, maximumAge: 600000 })
  })
}

/**
 * «Próximas cerca de ti» (T59b, V-1): the first thing in Home, a strip of compact cards with «Voy» on each. Without
 * events it is not there at all (D-053.2: no empty state in Home). Without a zone, one line offers «Usar mi ubicación»:
 * the GPS is asked only when she taps it and only the city and its centre are saved (D-052.12, D-055).
 */
export default function UpcomingNearStrip() {
  const { events, hasZone, loading, error, reload } = useUpcomingNear()
  const { setCurrentUser } = useAuth() ?? {}
  const [locating, setLocating] = useState(false)
  const [locateError, setLocateError] = useState(null)

  const useMyLocation = async () => {
    setLocating(true)
    setLocateError(null)
    try {
      const coords = await currentPosition()
      const zone = await zoneAt({ latitude: coords.latitude, longitude: coords.longitude })
      if (!zone) throw new Error(LOCATE_ERRORS.default)
      const me = await setHomeZoneRequest(zone)
      setCurrentUser?.((previous) => (previous ? { ...previous, city: me?.city ?? zone.city, homeZone: me?.homeZone ?? zone } : previous))
      reload()
    } catch (err) {
      setLocateError(LOCATE_ERRORS[err?.code] || LOCATE_ERRORS.default)
    } finally {
      setLocating(false)
    }
  }

  if (loading) {
    return (
      <div className="upcoming-strip upcoming-strip--loading" data-testid="upcoming-skeleton" aria-hidden="true">
        <Skeleton width="272px" height="168px" />
        <Skeleton width="272px" height="168px" />
      </div>
    )
  }
  // A failed strip does not take Home: the feed comes next as usual
  if (error) return null

  return (
    <>
      {events.length > 0 && (
        <section className="upcoming" aria-labelledby="upcoming-title">
          <h2 id="upcoming-title" className="upcoming__title">Próximas cerca de ti</h2>
          <ul className="upcoming-strip">
            {events.map((event) => (
              <li key={event.id} className="upcoming-strip__item">
                <EventCard event={event} variant="compact" />
              </li>
            ))}
          </ul>
        </section>
      )}
      {!hasZone && (
        <p className="upcoming-zone">
          Ve las quedadas de tu zona ·{' '}
          {canLocate() ? (
            <button type="button" className="upcoming-zone__action" onClick={useMyLocation} disabled={locating}>
              {locating ? 'Buscando tu zona…' : 'Usar mi ubicación'}
            </button>
          ) : (
            <Link to="/settings/profile" className="upcoming-zone__action">Elegir mi zona</Link>
          )}
        </p>
      )}
      {locateError && <p className="upcoming-zone upcoming-zone--error" role="alert">{locateError}</p>}
    </>
  )
}
