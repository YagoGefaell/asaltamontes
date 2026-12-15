import './LiveLabel.css'

/** «● En curso»: a small turquoise dot and text, no pill nor animation (Yago, PR 463). In the card and in the detail. */
export default function LiveLabel({ children = 'En curso' }) {
  return (
    <span className="event-live">
      <i className="event-live__dot" aria-hidden="true" />
      {children}
    </span>
  )
}
