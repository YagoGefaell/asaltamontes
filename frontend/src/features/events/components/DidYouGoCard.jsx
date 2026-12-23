import { useState } from 'react'
import Button from '../../../shared/forms/Button'
import FormError from '../../../shared/forms/FormError'
import { markMyAttendanceRequest } from '../services/events.service.js'
import './DidYouGoCard.css'
import { useTranslation } from 'react-i18next'

/**
 * «¿Fuiste?» (T79b, D-063): once the event is celebrated, whoever was going says whether she went, for 7 days. Without
 * an answer she stays «sin confirmar», which is not «no». Shown only while attendance is open and she was going.
 */
export default function DidYouGoCard({ event, onAnswered }) {
  const { t } = useTranslation()
  const [saving, setSaving] = useState(null)
  const [error, setError] = useState('')
  const [changing, setChanging] = useState(false)

  if (!event.attendanceOpen || event.myStatus !== 'GOING') return null

  const answer = async (attended) => {
    setSaving(attended)
    setError('')
    try {
      const updated = await markMyAttendanceRequest(event.id, attended)
      setChanging(false)
      onAnswered(updated)
    } catch (e) {
      setError(e.message)
    } finally {
      setSaving(null)
    }
  }

  const answered = event.myAttended != null && !changing
  return (
    <section className="did-you-go" aria-label={t('events.didYouGo.title')}>
      {answered ? (
        <div className="did-you-go__answered">
          <p className="did-you-go__title">{event.myAttended ? t('events.didYouGo.went') : t('events.didYouGo.didNotGo')}</p>
          <Button variant="ghost" size="small" onClick={() => setChanging(true)}>{t('eventForm.change')}</Button>
        </div>
      ) : (
        <>
          <p className="did-you-go__title">{t('events.didYouGo.title')}</p>
          <p className="did-you-go__hint">{t('events.didYouGo.hint')}</p>
          <div className="did-you-go__buttons">
            <Button onClick={() => answer(true)} loading={saving === true} disabled={saving != null}>{t('events.didYouGo.yes')}</Button>
            <Button variant="secondary" onClick={() => answer(false)} loading={saving === false} disabled={saving != null}>
              {t('events.didYouGo.no')}
            </Button>
          </div>
        </>
      )}
      <FormError message={error} />
    </section>
  )
}
