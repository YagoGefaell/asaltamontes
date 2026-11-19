import { useMemo, useRef, useState } from 'react'
import { FiChevronLeft, FiChevronRight } from 'react-icons/fi'
import { useMonthEvents } from '../hooks/useMonthEvents.js'
import EventCard from './EventCard.jsx'
import EmptyState from '../../../shared/ui/EmptyState.jsx'
import Skeleton from '../../../shared/ui/Skeleton.jsx'
import {
  bucketByDay, buildMonthGrid, currentMonth, defaultDay, madridDayKey, monthLabel, monthPrefix, shiftMonth,
} from '../utils/calendar.js'
import './EventsCalendar.css'

const WEEKDAYS = ['L', 'M', 'X', 'J', 'V', 'S', 'D']
const MAX_DOTS = 3
const SWIPE_PX = 50

function dayTitle(key) {
  const [y, m, d] = key.split('-').map(Number)
  return new Intl.DateTimeFormat('es', { weekday: 'long', day: 'numeric', month: 'long', timeZone: 'UTC' }).format(new Date(Date.UTC(y, m - 1, d)))
}

/** Month calendar with a dot per event and the cards of the chosen day underneath (T51b). `now` is for tests. */
export default function EventsCalendar({ mine, now }) {
  const today = madridDayKey(now ?? new Date())
  const [month, setMonth] = useState(() => currentMonth(now ?? new Date()))
  const [picked, setPicked] = useState(null) // 'YYYY-MM-DD' she tapped, only valid inside the month shown
  const touchX = useRef(null)
  const { events, loading, error, setEvents } = useMonthEvents(month, mine)

  const prefix = monthPrefix(month)
  const buckets = useMemo(() => bucketByDay(events), [events])
  const weeks = useMemo(() => buildMonthGrid(month), [month])
  const selected = picked?.startsWith(prefix) ? picked : defaultDay(buckets, today, prefix)
  const dayEvents = buckets[selected] ?? []

  const go = (delta) => { setMonth((m) => shiftMonth(m, delta)); setPicked(null) }
  const onTouchStart = (e) => { touchX.current = e.touches[0].clientX }
  const onTouchEnd = (e) => {
    if (touchX.current == null) return
    const dx = e.changedTouches[0].clientX - touchX.current
    touchX.current = null
    if (Math.abs(dx) >= SWIPE_PX) go(dx < 0 ? 1 : -1)
  }

  const replaceEvent = (updated) => setEvents((prev) => prev.map((e) => (e.id === updated.id ? { ...e, ...updated } : e)))

  return (
    <div className="events-calendar">
      <div className="events-calendar__head">
        <button type="button" aria-label="Mes anterior" onClick={() => go(-1)}><FiChevronLeft aria-hidden="true" /></button>
        <h2 aria-live="polite">{monthLabel(month)}</h2>
        <button type="button" aria-label="Mes siguiente" onClick={() => go(1)}><FiChevronRight aria-hidden="true" /></button>
      </div>

      <div className="events-calendar__grid" role="grid" aria-label={monthLabel(month)} onTouchStart={onTouchStart} onTouchEnd={onTouchEnd}>
        <div role="row" className="events-calendar__row">
          {WEEKDAYS.map((d) => <span key={d} role="columnheader" className="events-calendar__weekday">{d}</span>)}
        </div>
        {weeks.map((week) => (
          <div role="row" className="events-calendar__row" key={week[0].key}>
            {week.map((cell) => {
              const count = cell.inMonth ? (buckets[cell.key]?.length ?? 0) : 0
              const cls = ['events-calendar__day']
              if (cell.key === today) cls.push('events-calendar__day--today')
              // T56a: days gone by stay as history, dimmed (keys are YYYY-MM-DD, so they compare as text)
              if (cell.key < today) cls.push('events-calendar__day--past')
              if (cell.key === selected) cls.push('events-calendar__day--selected')
              return (
                <div role="gridcell" key={cell.key} aria-selected={cell.key === selected}>
                  {cell.inMonth ? (
                    <button
                      type="button"
                      className={cls.join(' ')}
                      aria-label={`${dayTitle(cell.key)}${count ? `, ${count} ${count === 1 ? 'quedada' : 'quedadas'}` : ''}`}
                      aria-current={cell.key === today ? 'date' : undefined}
                      onClick={() => setPicked(cell.key)}
                    >
                      <span>{cell.day}</span>
                      <span className="events-calendar__dots" aria-hidden="true" data-testid={`dots-${cell.key}`} data-count={count}>
                        {Array.from({ length: Math.min(count, MAX_DOTS) }, (_, i) => <i key={i} />)}
                      </span>
                    </button>
                  ) : <span className="events-calendar__day events-calendar__day--out" aria-hidden="true" />}
                </div>
              )
            })}
          </div>
        ))}
      </div>

      <div className="events-calendar__events">
        <h3 className="events-calendar__day-title">{dayTitle(selected)}</h3>
        {loading && <Skeleton height="104px" />}
        {!loading && error && <EmptyState title="No se han podido cargar las quedadas" description={error} />}
        {!loading && !error && dayEvents.length === 0 && <p className="events-calendar__empty">No hay quedadas este día.</p>}
        {!loading && dayEvents.map((event) => <EventCard key={event.id} event={event} grouped onChange={replaceEvent} />)}
      </div>
    </div>
  )
}
