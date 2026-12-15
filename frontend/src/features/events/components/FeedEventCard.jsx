import EventCard from './EventCard.jsx'
import { EVENT_ORIGINS } from '../utils/eventOrigins.js'
import './FeedEventCard.css'

/**
 * An event in the feed of Home (T59c, V-2): the full card (T58b) where it was published and, the day before, once more.
 * No line above it: the card already says «Mañana 9:30» and «Es mañana» lives in the day title of Quedadas (Yago, PR 463).
 * `card` is `{ event, kind, at }` from GET /api/feed.
 */
export default function FeedEventCard({ card }) {
  return (
    <div className="feed-event">
      <EventCard event={card.event} origin={EVENT_ORIGINS.HOME} />
    </div>
  )
}
