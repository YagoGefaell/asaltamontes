import { useState } from 'react'
import { Link } from 'react-router-dom'
import { FiCalendar, FiList, FiMap, FiSearch } from 'react-icons/fi'
import EventsList from '../../features/events/components/EventsList.jsx'
import EventsCalendar from '../../features/events/components/EventsCalendar.jsx'
import EventsMapSection from '../../features/events/components/EventsMapSection.jsx'
import PageHeader from '../../shared/ui/PageHeader.jsx'
import './Events.css'

// T110: the list is back and opens first, so the first event is in sight; the calendar and the map are other views
const VIEWS = [
  { id: 'list', label: 'Ver lista', icon: <FiList aria-hidden="true" /> },
  { id: 'calendar', label: 'Ver calendario', icon: <FiCalendar aria-hidden="true" /> },
  { id: 'map', label: 'Ver mapa', icon: <FiMap aria-hidden="true" /> },
]
const VIEW_KEY = 'events.view'
// T56b (Yago, 2026-11-20): no filter at all. Every view shows every event and highlights hers
const NO_FILTERS = {}

// The view she chose is remembered for the session only (T110), like «Todas | Mías» was (T51a)
function readView() {
  try {
    const saved = sessionStorage.getItem(VIEW_KEY)
    return VIEWS.some((v) => v.id === saved) ? saved : 'list'
  } catch {
    return 'list'
  }
}

function saveView(view) {
  try {
    sessionStorage.setItem(VIEW_KEY, view)
  } catch {
    // no storage (private window): the choice just does not survive a reload
  }
}

export default function Events() {
  const [view, setView] = useState(readView)

  const choose = (next) => {
    setView(next)
    saveView(next)
  }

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
                onClick={() => choose(id)}
              >
                {icon}
              </button>
            ))}
            {/* T63: creating moved to «+» in the bar; the search lives in the header */}
            <Link to="/search" aria-label="Buscar" title="Buscar"><FiSearch aria-hidden="true" /></Link>
          </>
        }
      />

      {view === 'list' && <EventsList />}
      {view === 'calendar' && <EventsCalendar />}
      {view === 'map' && <EventsMapSection filters={NO_FILTERS} />}
    </div>
  )
}
