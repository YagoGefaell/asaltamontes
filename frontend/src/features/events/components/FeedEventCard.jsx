import EventCard from './EventCard.jsx'
import { EVENT_ORIGINS } from '../utils/eventOrigins.js'
import { soonLabel } from '../utils/eventFormat.js'
import './FeedEventCard.css'

/**
 * An event in the feed of Home (T59c, V-2): the full card (T58b) where it was published and, the day before, once more
 * with the «Mañana» label (or «Hoy» if she sees it the same day). `card` is `{ event, kind, at }` from GET /api/feed.
 */
export default function FeedEventCard({ card }) {
  const { event, kind } = card
  const label = kind === 'TOMORROW' ? soonLabel(event.startsAt, event.timezone) : null
  return (
    <div className="feed-event">
      {label && <span className="feed-event__label">{label}</span>}
      <EventCard event={event} origin={EVENT_ORIGINS.HOME} />
    </div>
  )
}
