import EventCard from './EventCard.jsx'
import { useSimilarEvents } from '../hooks/useSimilarEvents.js'
import './SimilarEventNotice.css'
import { useTranslation } from 'react-i18next'

/**
 * T78 (D-062): «Ya hay una quedada cerca a esa hora» and the closest one as a compact card, so she can join it instead of
 * making a second one. Never a block: publishing stays as it is. `startsAt` is the ISO instant (null until valid).
 */
export default function SimilarEventNotice({ startsAt, latitude, longitude }) {
  const { t } = useTranslation()
  const events = useSimilarEvents(startsAt, latitude, longitude)
  if (events.length === 0) return null
  return (
    <section className="similar-event" aria-label={t('events.similar.label')} data-testid="similar-event">
      <p className="similar-event__text">{t('events.similar.text')}</p>
      <EventCard event={events[0]} variant="compact" />
    </section>
  )
}
