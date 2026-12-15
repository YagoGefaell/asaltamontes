import EventCard from './EventCard.jsx'
import { EventIcon } from './EventIcons.jsx'
import { EVENT_ORIGINS } from '../utils/eventOrigins.js'
import { soonLabel } from '../utils/eventFormat.js'
import './FeedEventCard.css'

/**
 * An event in the feed of Home (T59c, V-2): the full card (T58b) where it was published and, the day before, once more
 * with a quiet context line, «Es mañana» (or «Es hoy» if she sees it the same day). `card` is `{ event, kind, at }`
 * from GET /api/feed.
 */
export default function FeedEventCard({ card }) {
  const { event, kind } = card
  const label = kind === 'TOMORROW' ? soonLabel(event.startsAt, event.timezone) : null
  return (
    <div className="feed-event">
      {label && (
        <p className="feed-event__context">
          <EventIcon name="clock" />
          {label}
        </p>
      )}
      <EventCard event={event} origin={EVENT_ORIGINS.HOME} />
    </div>
  )
}
