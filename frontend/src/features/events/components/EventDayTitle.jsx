import { dayTitle, shiftDayKey } from '../utils/calendar.js'
import './EventDayTitle.css'

/**
 * The title over the cards of a day, with «Hoy» or «Mañana» in front (Yago, PR 463: «Es mañana» goes here, not in the
 * feed). Shared by the calendar and the list of /events (T110).
 */
export default function EventDayTitle({ dayKey, today, as = 'h3', id, className = '' }) {
  const Tag = as
  const soon = dayKey === today ? 'Hoy' : dayKey === shiftDayKey(today, 1) ? 'Mañana' : null
  return (
    <Tag id={id} className={['event-day-title', className].filter(Boolean).join(' ')}>
      {soon && <span className="event-day-title__soon">{soon} · </span>}
      {dayTitle(dayKey)}
    </Tag>
  )
}
