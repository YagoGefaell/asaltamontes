import { useState } from 'react'
import { Link } from 'react-router-dom'
import { FiCalendar, FiMap, FiSearch } from 'react-icons/fi'
import EventsCalendar from '../../features/events/components/EventsCalendar.jsx'
import EventsMapSection from '../../features/events/components/EventsMapSection.jsx'
import PageHeader from '../../shared/ui/PageHeader.jsx'
import './Events.css'

// T56b: no list any more, only the calendar (by default) and the map
const VIEWS = [
  { id: 'calendar', label: 'Ver calendario', icon: <FiCalendar aria-hidden="true" /> },
  { id: 'map', label: 'Ver mapa', icon: <FiMap aria-hidden="true" /> },
]
// T56b (Yago, 2026-11-20): no filter at all. Both views show every event and highlight hers
const NO_FILTERS = {}

export default function Events() {
  const [view, setView] = useState('calendar')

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
            {/* T63: creating moved to «+» in the bar; the search lives in the header */}
            <Link to="/search" aria-label="Buscar" title="Buscar"><FiSearch aria-hidden="true" /></Link>
          </>
        }
      />

      {view === 'map' ? <EventsMapSection filters={NO_FILTERS} /> : <EventsCalendar />}
    </div>
  )
}
