import { useMemo, useRef, useState } from 'react'
import { FiChevronLeft, FiChevronRight } from 'react-icons/fi'
import { useMonthEvents } from '../hooks/useMonthEvents.js'
import { useAuth } from '../../auth/hooks/useAuth.js'
import { isMine } from '../utils/eventFormat.js'
import EventCard from './EventCard.jsx'
import { EVENT_ORIGINS } from '../utils/eventOrigins.js'
import { useTranslation } from 'react-i18next'
import EmptyState from '../../../shared/ui/EmptyState.jsx'
import ConnectionNotice from '../../../shared/ui/ConnectionNotice.jsx'
import EmptyNote from '../../../shared/ui/EmptyNote.jsx'
import Skeleton from '../../../shared/ui/Skeleton.jsx'
import {
  bucketByDay, buildMonthGrid, currentMonth, defaultDay, madridDayKey, monthLabel, monthPrefix, shiftDayKey, shiftMonth,
} from '../utils/calendar.js'
import './EventsCalendar.css'
import { intlLocale } from "../../../i18n/locale.js";

const MAX_DOTS = 3
const SWIPE_PX = 50

function dayTitle(key) {
  const [y, m, d] = key.split('-').map(Number)
  return new Intl.DateTimeFormat(intlLocale(), { weekday: 'long', day: 'numeric', month: 'long', timeZone: 'UTC' }).format(new Date(Date.UTC(y, m - 1, d)))
}

/** The title over the cards of the chosen day, with «Hoy» or «Mañana» in front (Yago, PR 463: «Es mañana» goes here, not in the feed). */
function DayTitle({ dayKey, today }) {
  const { t } = useTranslation();
  const soon = dayKey === today ? t('events.calendar.today') : dayKey === shiftDayKey(today, 1) ? t('events.calendar.tomorrow') : null
  return (
    <h3 className="events-calendar__day-title">
      {soon && <span className="events-calendar__soon">{soon} · </span>}
      {dayTitle(dayKey)}
    </h3>
  )
}

/** T86b: an empty day says so and, if it has not gone by, links to creating one; an empty month asks for the first. */
function DayEmpty({ monthEmpty, past }) {
  const { t } = useTranslation();
  if (past) return <EmptyNote className="events-calendar__empty" text={t('events.calendar.emptyDay')} />
  return monthEmpty
    ? <EmptyNote className="events-calendar__empty" text={t('events.calendar.emptyMonth')} actionLabel={t('events.calendar.createFirst')} to="/events/new" />
    : <EmptyNote className="events-calendar__empty" text={t('events.calendar.emptyDay')} actionLabel={t('events.calendar.createOne')} to="/events/new" />
}

/**
 * Month calendar with a dot per event and the cards of the chosen day underneath (T51b). Every event, hers in turquoise
 * and first (T56b). `now` is for tests.
 */
export default function EventsCalendar({ now }) {
  const { currentUser } = useAuth() ?? {}
  const username = currentUser?.username
  const today = madridDayKey(now ?? new Date())
  const [month, setMonth] = useState(() => currentMonth(now ?? new Date()))
  const [picked, setPicked] = useState(null) // 'YYYY-MM-DD' she tapped, only valid inside the month shown
  const touchX = useRef(null)
  const { t } = useTranslation()
  const { events, loading, error, offline, setEvents, retry } = useMonthEvents(month, false)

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
        <button type="button" aria-label={t('events.calendar.previous')} onClick={() => go(-1)}><FiChevronLeft aria-hidden="true" /></button>
        <h2 aria-live="polite">{monthLabel(month)}</h2>
        <button type="button" aria-label={t('events.calendar.next')} onClick={() => go(1)}><FiChevronRight aria-hidden="true" /></button>
      </div>

      <div className="events-calendar__grid" role="grid" aria-label={monthLabel(month)} onTouchStart={onTouchStart} onTouchEnd={onTouchEnd}>
        <div role="row" className="events-calendar__row">
          {[...t('events.calendar.weekdays')].map((d, i) => <span key={i} role="columnheader" className="events-calendar__weekday">{d}</span>)}
        </div>
        {weeks.map((week) => (
          <div role="row" className="events-calendar__row" key={week[0].key}>
            {week.map((cell) => {
              const dayList = cell.inMonth ? (buckets[cell.key] ?? []) : []
              const count = dayList.length
              const mineCount = dayList.filter((event) => isMine(event, username)).length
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
                      aria-label={`${dayTitle(cell.key)}${count ? `, ${t('events.calendar.count', { count })}` : ''}${mineCount ? `, ${t('events.calendar.mine', { count: mineCount })}` : ''}`}
                      aria-current={cell.key === today ? 'date' : undefined}
                      onClick={() => setPicked(cell.key)}
                    >
                      <span>{cell.day}</span>
                      <span className="events-calendar__dots" aria-hidden="true" data-testid={`dots-${cell.key}`} data-count={count} data-mine={mineCount}>
                        {/* Hers first, so a busy day still shows that one of them is hers */}
                        {Array.from({ length: Math.min(count, MAX_DOTS) }, (_, i) => (
                          <i key={i} className={i < mineCount ? 'events-calendar__dot--mine' : undefined} />
                        ))}
                      </span>
                    </button>
                  ) : <span className="events-calendar__day events-calendar__day--out" aria-hidden="true" />}
                </div>
              )
            })}
          </div>
        ))}
      </div>

      {events.some((event) => isMine(event, username)) && (
        <p className="events-calendar__legend"><i aria-hidden="true" /> {t('events.calendar.legend')}</p>
      )}

      <div className="events-calendar__events">
        <DayTitle dayKey={selected} today={today} />
        {loading && <Skeleton height="104px" />}
        {!loading && error && offline && <ConnectionNotice title={t('offline.events')} onRetry={retry} />}
        {!loading && error && !offline && <EmptyState title={t('offline.events')} description={error} />}
        {!loading && !error && dayEvents.length === 0 && <DayEmpty monthEmpty={events.length === 0} past={selected < today} />}
        {!loading && dayEvents.map((event) => <EventCard key={event.id} event={event} grouped onChange={replaceEvent} origin={EVENT_ORIGINS.EVENTS} />)}
      </div>
    </div>
  )
}
