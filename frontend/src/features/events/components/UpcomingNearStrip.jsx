import { Link } from 'react-router-dom'
import EventCard from './EventCard.jsx'
import { EVENT_ORIGINS } from '../utils/eventOrigins.js'
import { canLocate, useLocateZone } from '../hooks/useLocateZone.js'
import '../../../shared/ui/SectionTitle.css'
import './UpcomingNearStrip.css'
import { useTranslation } from 'react-i18next'

/**
 * «Próximas cerca de ti» (T59b, V-1): a strip of compact cards with «Voy» on each, interleaved in the feed of Home like
 * the suggestions (Yago, PR 405; the data comes from Home, useUpcomingNear). Without events it is not there at all
 * (D-053.2: no empty state in Home). Without a zone, one line offers «Usar mi ubicación»: the GPS is asked only when
 * she taps it and only the city and its centre are saved (D-052.12, D-055).
 */
export default function UpcomingNearStrip({ events = [], hasZone = true, reload }) {
  const { t } = useTranslation()
  const { locate, locating, error: locateError } = useLocateZone(reload)

  return (
    <div className="upcoming">
      {events.length > 0 && (
        <section aria-labelledby="upcoming-title">
          <h2 id="upcoming-title" className="section-title upcoming__title">{t('events.upcoming.title')}</h2>
          <ul className="upcoming-strip">
            {events.map((event) => (
              <li key={event.id} className="upcoming-strip__item">
                <EventCard event={event} variant="compact" origin={EVENT_ORIGINS.HOME} />
              </li>
            ))}
          </ul>
        </section>
      )}
      {!hasZone && (
        <p className="upcoming-zone">
          {t('events.upcoming.zone')} ·{' '}
          {canLocate() ? (
            <button type="button" className="upcoming-zone__action" onClick={locate} disabled={locating}>
              {locating ? t('events.upcoming.locating') : t('eventForm.useLocation')}
            </button>
          ) : (
            <Link to="/settings/profile" className="upcoming-zone__action">{t('events.upcoming.chooseZone')}</Link>
          )}
        </p>
      )}
      {locateError && <p className="upcoming-zone upcoming-zone--error" role="alert">{locateError}</p>}
    </div>
  )
}
