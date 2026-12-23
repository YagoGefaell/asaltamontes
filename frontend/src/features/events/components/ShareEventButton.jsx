import { useEffect, useRef, useState } from 'react'
import { FaShareAlt } from 'react-icons/fa'
import { shareUrl } from '../utils/eventFormat.js'
import { eventSharedRequest } from '../services/events.service.js'
import './EventActions.css'
import { useTranslation } from 'react-i18next'

/**
 * Shares the link of the event with the Web Share API; where it does not exist (desktop browsers) the link is
 * copied and the label says so in place (no pop-up, DESIGN «Diálogos y avisos»). Once shared, the server is told (T69a).
 */
export default function ShareEventButton({ event, onError }) {
  const { t } = useTranslation()
  const [copied, setCopied] = useState(false)
  const timer = useRef(null)

  useEffect(() => () => clearTimeout(timer.current), [])

  const handleShare = async () => {
    onError?.('')
    const url = shareUrl(event)
    try {
      if (navigator.share) {
        await navigator.share({ title: event.title, url })
        eventSharedRequest(event.id, 'NATIVE')
        return
      }
      await navigator.clipboard.writeText(url)
      eventSharedRequest(event.id, 'COPY')
      setCopied(true)
      clearTimeout(timer.current)
      timer.current = setTimeout(() => setCopied(false), 2500)
    } catch (err) {
      // She closed the share sheet: not an error
      if (err?.name !== 'AbortError') onError?.(t('events.share.error'))
    }
  }

  return (
    <button type="button" className="event-action" onClick={handleShare} aria-label={t('events.share.label')}>
      <FaShareAlt aria-hidden="true" />
      <span aria-live="polite">{copied ? t('events.share.copied') : t('events.share.short')}</span>
    </button>
  )
}
