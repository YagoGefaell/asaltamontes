import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import Button from '../../../shared/forms/Button'
import FormError from '../../../shared/forms/FormError'
import { getPendingAttendanceRequest, markMyAttendanceRequest } from '../services/events.service.js'
import './PendingAttendanceCards.css'

/**
 * T79c: on Home, the celebrated events that still wait for her «¿Fuiste?» (at most 3). Answering removes the card;
 * with none pending nothing is shown (D-053.2: no empty states on Home). Short texts (D-075.4).
 */
export default function PendingAttendanceCards() {
  const [pending, setPending] = useState([])
  const [saving, setSaving] = useState(null)
  const [error, setError] = useState('')

  useEffect(() => {
    let active = true
    getPendingAttendanceRequest().then((list) => active && setPending(list)).catch(() => {})
    return () => {
      active = false
    }
  }, [])

  if (pending.length === 0) return null

  const answer = async (event, attended) => {
    setSaving(event.id)
    setError('')
    try {
      await markMyAttendanceRequest(event.id, attended)
      setPending((list) => list.filter((e) => e.id !== event.id))
    } catch (e) {
      setError(e.message)
    } finally {
      setSaving(null)
    }
  }

  return (
    <section className="pending-attendance" aria-label="¿Fuiste?">
      {pending.map((event) => (
        <div key={event.id} className="pending-attendance__card">
          <p className="pending-attendance__title">
            ¿Fuiste a <Link to={`/events/${event.id}`}>«{event.title}»</Link>?
          </p>
          <div className="pending-attendance__buttons">
            <Button size="small" onClick={() => answer(event, true)} disabled={saving === event.id}>Sí, fui</Button>
            <Button size="small" variant="secondary" onClick={() => answer(event, false)} disabled={saving === event.id}>
              No pude ir
            </Button>
          </div>
        </div>
      ))}
      <FormError message={error} />
    </section>
  )
}
