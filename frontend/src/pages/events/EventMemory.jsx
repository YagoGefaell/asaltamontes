import { useEffect, useMemo, useState } from 'react'
import { useNavigate, useParams, useSearchParams } from 'react-router-dom'
import { getEventMemoryRequest, getEventPhotosRequest } from '../../features/events/services/eventPhotos.service.js'
import {
  canShareFiles, loadCardImage, memoryCardText, renderMemoryCard, shareMemoryCard,
} from '../../features/events/utils/memoryCard.js'
import Button from '../../shared/forms/Button.jsx'
import FormError from '../../shared/forms/FormError.jsx'
import EmptyState from '../../shared/ui/EmptyState.jsx'
import PageHeader from '../../shared/ui/PageHeader.jsx'
import Skeleton from '../../shared/ui/Skeleton.jsx'
import useBack from '../../shared/hooks/useBack'
import './EventMemory.css'

/**
 * T89b (P5, brief D-2): the «Recuerdo» card of an event she went to, 1080×1920 for stories. She picks one of the photos
 * of the event (or none) and shares the image, or downloads it where the browser cannot share files.
 */
export default function EventMemory() {
  const { id } = useParams()
  const navigate = useNavigate()
  const [searchParams] = useSearchParams()
  const goBack = useBack(`/events/${encodeURIComponent(id)}`)
  const [memory, setMemory] = useState(null)
  const [photos, setPhotos] = useState([])
  const [loadError, setLoadError] = useState(null)
  const [reload, setReload] = useState(0)
  const [chosen, setChosen] = useState(() => searchParams.get('photo'))
  const [card, setCard] = useState(null)
  const [cardError, setCardError] = useState('')
  const [shareError, setShareError] = useState('')
  const [sharing, setSharing] = useState(false)
  const shareable = useMemo(() => canShareFiles(), [])

  useEffect(() => {
    let active = true
    setLoadError(null)
    Promise.all([getEventMemoryRequest(id), getEventPhotosRequest(id).catch(() => ({ items: [] }))])
      .then(([data, page]) => {
        if (!active) return
        setMemory(data)
        setPhotos(page.items)
        // Her choice from the gallery, or the first photo if there is one
        setChosen((current) => (page.items.some((p) => p.id === current) ? current : page.items[0]?.id ?? null))
      })
      .catch((e) => active && setLoadError(e))
    return () => {
      active = false
    }
  }, [id, reload])

  const photo = photos.find((p) => p.id === chosen) || null

  // The card is drawn again whenever she picks another photo
  useEffect(() => {
    if (!memory) return undefined
    let active = true
    let url = null
    setCardError('')
    const draw = async () => {
      const image = photo ? await loadCardImage(photo.urls?.large || photo.urls?.medium) : null
      const blob = await renderMemoryCard(memory, image)
      if (!active) return
      url = URL.createObjectURL(blob)
      setCard({ blob, url })
    }
    draw().catch((e) => active && setCardError(e.message || 'No se ha podido crear la imagen'))
    return () => {
      active = false
      if (url) URL.revokeObjectURL(url)
    }
  }, [memory, photo])

  const share = async () => {
    setShareError('')
    setSharing(true)
    try {
      await shareMemoryCard(card.blob, { text: memory.next ? memoryCardText(memory).next.url : undefined })
    } catch (e) {
      setShareError(e.message)
    } finally {
      setSharing(false)
    }
  }

  const header = <PageHeader onBack={goBack} backLabel="Volver a la quedada" title="Recuerdo" />

  if (loadError) {
    return (
      <div className="event-memory">
        {header}
        <EmptyState
          title={loadError.status === 403 ? 'Solo para quienes fueron' : 'No se ha podido cargar el recuerdo'}
          description={loadError.status === 403 ? null : loadError.message}
          action={loadError.status === 403
            ? <Button variant="outline" onClick={() => navigate(`/events/${encodeURIComponent(id)}`)}>Ver la quedada</Button>
            : <Button variant="outline" onClick={() => setReload((n) => n + 1)}>Reintentar</Button>}
        />
      </div>
    )
  }

  return (
    <div className="event-memory">
      {header}
      <div className="event-memory__content">
        <div className="event-memory__preview">
          {card && !cardError ? (
            <img src={card.url} alt="Tarjeta de recuerdo de la quedada" />
          ) : (
            !cardError && <Skeleton className="event-memory__skeleton" height="100%" />
          )}
          {cardError && <div className="event-memory__card-error"><FormError message={cardError} /></div>}
        </div>

        {photos.length > 0 && (
          <div className="event-memory__photos" role="radiogroup" aria-label="Foto de la tarjeta">
            <button
              type="button"
              role="radio"
              aria-checked={chosen === null}
              className="event-memory__photo event-memory__photo--none"
              onClick={() => setChosen(null)}
            >
              Sin foto
            </button>
            {photos.map((p, index) => (
              <button
                key={p.id}
                type="button"
                role="radio"
                aria-checked={chosen === p.id}
                aria-label={`Foto ${index + 1}`}
                className="event-memory__photo"
                onClick={() => setChosen(p.id)}
              >
                <img src={p.urls?.thumb || p.urls?.medium} alt="" />
              </button>
            ))}
          </div>
        )}

        <Button className="event-memory__share" onClick={share} loading={sharing} disabled={!card || sharing}>
          {shareable ? 'Compartir' : 'Descargar imagen'}
        </Button>
        <FormError message={shareError} />
      </div>
    </div>
  )
}
