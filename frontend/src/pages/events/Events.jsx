import { useState } from 'react'
import { Link } from 'react-router-dom'
import { FiCalendar, FiMap, FiSearch } from 'react-icons/fi'
import EventsCalendar from '../../features/events/components/EventsCalendar.jsx'
import EventsMapSection from '../../features/events/components/EventsMapSection.jsx'
import PageHeader from '../../shared/ui/PageHeader.jsx'
import './Events.css'
import { useTranslation } from 'react-i18next'

// T56b: no list any more, only the calendar (by default) and the map
// The label of each one is events.views.<id>
const VIEWS = [
  { id: 'calendar', icon: <FiCalendar aria-hidden="true" /> },
  { id: 'map', icon: <FiMap aria-hidden="true" /> },
]
// T56b (Yago, 2026-11-20): no filter at all. Both views show every event and highlight hers
const NO_FILTERS = {}

export default function Events() {
  const { t } = useTranslation()
  const [view, setView] = useState('calendar')

  return (
    <div className="events-page">
      <PageHeader
        title={t('nav.events')}
        actions={
          <>
            {VIEWS.map(({ id, icon }) => (
              <button
                key={id}
                type="button"
                aria-label={t(`events.views.${id}`)}
                aria-pressed={view === id}
                className={view === id ? 'events-page__view events-page__view--active' : 'events-page__view'}
                onClick={() => setView(id)}
              >
                {icon}
              </button>
            ))}
            {/* T63: creating moved to «+» in the bar; the search lives in the header */}
            <Link to="/search" aria-label={t('events.search')} title={t('events.search')}><FiSearch aria-hidden="true" /></Link>
          </>
        }
      />

      {view === 'map' ? <EventsMapSection filters={NO_FILTERS} /> : <EventsCalendar />}
    </div>
  )
}
