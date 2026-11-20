import { useMemo, useState } from 'react'
import { Link } from 'react-router-dom'
import { FiCalendar, FiMap, FiPlus } from 'react-icons/fi'
import EventsCalendar from '../../features/events/components/EventsCalendar.jsx'
import EventsMapSection from '../../features/events/components/EventsMapSection.jsx'
import PageHeader from '../../shared/ui/PageHeader.jsx'
import { Chip, ChipRow } from '../../shared/ui/Chip.jsx'
import './Events.css'

// T56b: no list any more, only the calendar (by default) and the map
const VIEWS = [
  { id: 'calendar', label: 'Ver calendario', icon: <FiCalendar aria-hidden="true" /> },
  { id: 'map', label: 'Ver mapa', icon: <FiMap aria-hidden="true" /> },
]
const SCOPE_KEY = 'events.scope'

// The «Mías» chip is remembered for the session only (T51a)
function readMine() {
  try {
    return sessionStorage.getItem(SCOPE_KEY) === 'mine'
  } catch {
    return false
  }
}

function saveMine(mine) {
  try {
    sessionStorage.setItem(SCOPE_KEY, mine ? 'mine' : 'all')
  } catch {
    // no storage (private window): the choice just does not survive a reload
  }
}

export default function Events() {
  const [mine, setMine] = useState(readMine)
  const [view, setView] = useState('calendar')
  // Stable object: the map reloads its query when the filters change
  const mapFilters = useMemo(() => ({ mine }), [mine])

  const toggleMine = () => {
    setMine((current) => {
      saveMine(!current)
      return !current
    })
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
                onClick={() => setView(id)}
              >
                {icon}
              </button>
            ))}
            <Link to="/events/new" aria-label="Crear quedada" title="Crear quedada"><FiPlus aria-hidden="true" /></Link>
          </>
        }
      />

      {/* D-047: one chip that is on or off instead of «Todas | Mías»; off, she sees them all */}
      <ChipRow label="Filtrar quedadas" className="events-page__filters">
        <Chip selected={mine} onClick={toggleMine}>Mías</Chip>
      </ChipRow>

      {view === 'map' ? <EventsMapSection filters={mapFilters} /> : <EventsCalendar mine={mine} />}
    </div>
  )
}
