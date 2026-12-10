import { useEffect, useRef, useState } from 'react'
import { FaWhatsapp } from 'react-icons/fa'
import { FiLink } from 'react-icons/fi'
import Button from '../../../shared/forms/Button.jsx'
import FormError from '../../../shared/forms/FormError.jsx'
import EventCard from './EventCard.jsx'
import { EventIcon } from './EventIcons.jsx'
import { shareUrl, whatsappUrl } from '../utils/eventFormat.js'
import { eventSharedRequest } from '../services/events.service.js'
import '../../../shared/forms/Button.css'
import './PublishedPanel.css'

/**
 * Right after publishing (T64a, UX-8): the final card and «Compartir por WhatsApp», on top of the event and only that
 * first time. No pop-up (D-052, interpretations): it is part of the page.
 */
export default function PublishedPanel({ event }) {
  const [copied, setCopied] = useState(false)
  const [error, setError] = useState('')
  const timer = useRef(null)
  useEffect(() => () => clearTimeout(timer.current), [])

  const copy = async () => {
    setError('')
    try {
      await navigator.clipboard.writeText(shareUrl(event))
      eventSharedRequest(event.id, 'COPY')
      setCopied(true)
      clearTimeout(timer.current)
      timer.current = setTimeout(() => setCopied(false), 2500)
    } catch {
      setError('No se ha podido copiar. Copia el enlace desde la barra del navegador.')
    }
  }

  return (
    <section className="published-panel" aria-labelledby="published-panel-title">
      <p id="published-panel-title" className="published-panel__title"><EventIcon name="check" /> Publicada</p>
      <p className="published-panel__text">Compártela con quien aún no está en la app.</p>
      <EventCard event={event} asLink={false} />
      <a className="btn primary medium published-panel__whatsapp" href={whatsappUrl(event)} target="_blank" rel="noopener noreferrer"
        onClick={() => eventSharedRequest(event.id, 'WHATSAPP')}>
        <FaWhatsapp aria-hidden="true" /> Compartir por WhatsApp
      </a>
      <Button variant="ghost" onClick={copy} className="published-panel__copy">
        <FiLink aria-hidden="true" /> <span aria-live="polite">{copied ? 'Enlace copiado' : 'Copiar enlace'}</span>
      </Button>
      <FormError message={error} />
    </section>
  )
}
