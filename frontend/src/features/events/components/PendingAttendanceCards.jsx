import { useEffect, useRef, useState } from 'react'
import { Link } from 'react-router-dom'
import { getPendingAttendanceRequest, markMyAttendanceRequest } from '../services/events.service.js'
import './PendingAttendanceCards.css'

/**
 * T79c: on Home, one card asks «¿Fuiste?» for the celebrated events she has not answered (at most 3, one at a time).
 * T120: the whole title, wrapped, with Sí and No below it. Answering brings the next one into the same card and, after
 * the last, «Gracias» stays in its place until she leaves Home; the card never shrinks, so the feed below does not move
 * up (Yago, PR 425). With none pending nothing is shown (D-053.2).
 */
export default function PendingAttendanceCards() {
  const [pending, setPending] = useState(null)
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState('')
  const [minHeight, setMinHeight] = useState(0)
  const card = useRef(null)

  useEffect(() => {
    let active = true
    getPendingAttendanceRequest().then((list) => active && setPending(list)).catch(() => {})
    return () => {
      active = false
    }
  }, [])

  // Not loaded, or nothing to ask when Home opened: no row at all. Emptied by her answers: «Gracias» keeps the row
  if (pending === null || (pending.length === 0 && !pending.answered)) return null

  const event = pending[0]

  const answer = async (attended) => {
    setSaving(true)
    setError('')
    try {
      await markMyAttendanceRequest(event.id, attended)
      setMinHeight((height) => Math.max(height, card.current?.offsetHeight ?? 0))
      setPending((list) => Object.assign(list.slice(1), { answered: true }))
    } catch (e) {
      setError(e.message)
    } finally {
      setSaving(false)
    }
  }

  return (
    <section ref={card} className="pending-attendance" aria-label="¿Fuiste?" aria-live="polite"
      style={minHeight ? { minHeight } : undefined}>
      {event ? (
        <>
          <p className="pending-attendance__title">
            ¿Fuiste a <Link to={`/events/${event.id}`}>{event.title}</Link>?
          </p>
          {error && <p className="pending-attendance__error" role="alert">{error}</p>}
          <div className="pending-attendance__answers">
            <button type="button" className="pending-attendance__answer pending-attendance__answer--yes"
              onClick={() => answer(true)} disabled={saving}>Sí</button>
            <button type="button" className="pending-attendance__answer" onClick={() => answer(false)} disabled={saving}>
              No
            </button>
          </div>
        </>
      ) : (
        <p className="pending-attendance__title">Gracias, apuntado ✓</p>
      )}
    </section>
  )
}
