import { useEffect, useRef, useState } from 'react'
import { FiRepeat } from 'react-icons/fi'
import Button from '../../../shared/forms/Button.jsx'
import { consumePushAction } from '../../push/pushActions.js'
import { joinSeriesRequest, leaveEventRequest, leaveSeriesRequest, staySeriesRequest } from '../services/events.service.js'
import { formatRepeat, hasStarted } from '../utils/eventFormat.js'
import './SeriesRow.css'
import { useTranslation } from 'react-i18next'

const IN_IT = ['GOING', 'WAITLIST', 'MAYBE']

/**
 * T80b (D-065): «Se repite cada martes» on an occurrence of a series. «Apuntarme a todas» puts her in every one still to
 * start and the next ones; «Voy» in the bar is «solo a esta». Once in, «Vas a todas» and «Salir de la serie». Nothing for
 * a series that ended or was cancelled; the organizer only reads it (she goes to all).
 * T80c: `week` comes from the 24 h reminder: 'ask' (tapped) shows «Esta semana no puedo» at hand; 'skip' (its button)
 * leaves this one at once, only if the notification marked it (a pasted link just shows the button). While «¿Sigues en
 * la serie?» waits for her answer, «Sí» / «Salir» replace «Salir de la serie».
 * `onChange(event)` gets the occurrence as the server returns it; `onGone()` when a block hides it from her (204).
 */
export default function SeriesRow({ event, isOrganizer = false, week = null, onChange, onGone, onError }) {
  const { t } = useTranslation()
  const [pending, setPending] = useState(null)
  const skipTried = useRef(false)
  const series = event.series
  const repeat = formatRepeat(series)
  const member = Boolean(series?.member)
  const open = event.status === 'SCHEDULED' && !hasStarted(event)
  const canSkip = Boolean(repeat) && !isOrganizer && open && IN_IT.includes(event.myStatus)

  const run = (key, request) => async () => {
    setPending(key)
    onError?.('')
    try {
      const updated = await request(event.id)
      if (updated?.id) onChange(updated)
      else onGone?.()
    } catch (err) {
      onError?.(err.message)
    } finally {
      setPending(null)
    }
  }
  const skipWeek = run('skip', leaveEventRequest)

  useEffect(() => {
    if (week !== 'skip' || !canSkip || skipTried.current) return
    skipTried.current = true
    consumePushAction(`/events/${event.id}?week=skip`).then((fromButton) => {
      if (fromButton) skipWeek()
    })
  })

  if (!repeat) return null
  const canJoin = !isOrganizer && !member && open
  const asked = member && !isOrganizer && Boolean(series.stillInAsked)
  const busy = pending != null

  return (
    <>
      <div className="event-series">
        <p className="event-series__text">
          <FiRepeat aria-hidden="true" className="event-series__icon" />
          <span>{repeat}{member && ` · ${t('events.series.member')}`}</span>
        </p>
        {canJoin && (
          <Button variant="outline" size="small" onClick={run('join', joinSeriesRequest)} disabled={busy} loading={pending === 'join'}>
            {t('events.series.join')}
          </Button>
        )}
        {member && !isOrganizer && !asked && (
          <Button variant="ghost" size="small" onClick={run('leave', leaveSeriesRequest)} disabled={busy} loading={pending === 'leave'}>
            {t('events.series.leave')}
          </Button>
        )}
      </div>
      {asked && (
        <section className="series-prompt" aria-label={t('events.series.ask')}>
          <p className="series-prompt__title">{t('events.series.ask')}</p>
          <div className="series-prompt__buttons">
            <Button onClick={run('stay', staySeriesRequest)} disabled={busy} loading={pending === 'stay'}>{t('events.yes')}</Button>
            <Button variant="secondary" onClick={run('leave', leaveSeriesRequest)} disabled={busy} loading={pending === 'leave'}>
              {t('events.action.leave')}
            </Button>
          </div>
        </section>
      )}
      {canSkip && (week === 'ask' || week === 'skip') && (
        <Button variant="secondary" className="series-skip" onClick={skipWeek} disabled={busy} loading={pending === 'skip'}>
          {t('events.series.skip')}
        </Button>
      )}
    </>
  )
}
