import { useState } from 'react'
import { FiRepeat } from 'react-icons/fi'
import Button from '../../../shared/forms/Button.jsx'
import { joinSeriesRequest, leaveSeriesRequest } from '../services/events.service.js'
import { formatRepeat, hasStarted } from '../utils/eventFormat.js'
import './SeriesRow.css'

/**
 * T80b (D-065): «Se repite cada martes» on an occurrence of a series. «Apuntarme a todas» puts her in every one still to
 * start and the next ones; «Voy» in the bar is «solo a esta». Once in, «Vas a todas» and «Salir de la serie». Nothing for
 * a series that ended or was cancelled; the organizer only reads it (she goes to all).
 * `onChange(event)` gets the occurrence as the server returns it; `onGone()` when a block hides it from her (204).
 */
export default function SeriesRow({ event, isOrganizer = false, onChange, onGone, onError }) {
  const [pending, setPending] = useState(false)
  const repeat = formatRepeat(event.series)
  if (!repeat) return null

  const member = Boolean(event.series.member)
  const open = event.status === 'SCHEDULED' && !hasStarted(event)
  const canJoin = !isOrganizer && !member && open

  const run = (request) => async () => {
    setPending(true)
    onError?.('')
    try {
      const updated = await request(event.id)
      if (updated?.id) onChange(updated)
      else onGone?.()
    } catch (err) {
      onError?.(err.message)
    } finally {
      setPending(false)
    }
  }

  return (
    <div className="event-series">
      <p className="event-series__text">
        <FiRepeat aria-hidden="true" className="event-series__icon" />
        <span>{repeat}{member && ' · Vas a todas'}</span>
      </p>
      {canJoin && (
        <Button variant="outline" size="small" onClick={run(joinSeriesRequest)} disabled={pending} loading={pending}>
          Apuntarme a todas
        </Button>
      )}
      {member && !isOrganizer && (
        <Button variant="ghost" size="small" onClick={run(leaveSeriesRequest)} disabled={pending} loading={pending}>
          Salir de la serie
        </Button>
      )}
    </div>
  )
}
