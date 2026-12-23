import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { getPendingAttendanceRequest, markMyAttendanceRequest } from '../services/events.service.js'
import './PendingAttendanceCards.css'
import { useTranslation } from 'react-i18next'

/**
 * T79c: on Home, one row of fixed height asks «¿Fuiste?» for the celebrated events she has not answered (at most 3,
 * one at a time). Answering brings the next one into the same row and, after the last, «Gracias» stays in its place
 * until she leaves Home: the feed below never moves (Yago, PR 425). With none pending nothing is shown (D-053.2).
 */
export default function PendingAttendanceCards() {
  const { t } = useTranslation()
  const [pending, setPending] = useState(null)
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState('')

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
      setPending((list) => Object.assign(list.slice(1), { answered: true }))
    } catch (e) {
      setError(e.message)
    } finally {
      setSaving(false)
    }
  }

  return (
    <section className="pending-attendance" aria-label={t('events.didYouGo.title')} aria-live="polite">
      {event ? (
        <>
          <p className={`pending-attendance__title${error ? ' pending-attendance__title--error' : ''}`}>
            {error || <>{t('events.didYouGo.before')}<Link to={`/events/${event.id}`}>{event.title}</Link>{t('events.didYouGo.after')}</>}
          </p>
          <button type="button" className="pending-attendance__answer pending-attendance__answer--yes"
            onClick={() => answer(true)} disabled={saving}>{t('events.yes')}</button>
          <button type="button" className="pending-attendance__answer" onClick={() => answer(false)} disabled={saving}>
            {t('events.no')}
          </button>
        </>
      ) : (
        <p className="pending-attendance__title">{t('events.didYouGo.thanks')}</p>
      )}
    </section>
  )
}
