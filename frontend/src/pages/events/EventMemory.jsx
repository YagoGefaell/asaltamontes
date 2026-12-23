import { useEffect, useRef, useState } from 'react'
import { useNavigate, useParams, useSearchParams } from 'react-router-dom'
import { getEventMemoryRequest, getEventPhotosRequest } from '../../features/events/services/eventPhotos.service.js'
import { loadCardImage, renderMemoryCard, saveMemoryCard } from '../../features/events/utils/memoryCard.js'
import Button from '../../shared/forms/Button.jsx'
import FormError from '../../shared/forms/FormError.jsx'
import EmptyState from '../../shared/ui/EmptyState.jsx'
import PageHeader from '../../shared/ui/PageHeader.jsx'
import Skeleton from '../../shared/ui/Skeleton.jsx'
import useBack from '../../shared/hooks/useBack'
import './EventMemory.css'
import { useTranslation } from 'react-i18next'
import i18n from '../../i18n/index.js'

/**
 * T89b (P5, brief D-2): the «Recuerdo» card of an event she went to, 1080×1920 for stories. She picks one of the photos
 * of the event (or none) and saves the image: on phones from the share sheet (to the photos, or straight to a story).
 */
export default function EventMemory() {
  const { t } = useTranslation()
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
  const [saveError, setSaveError] = useState('')
  const [saving, setSaving] = useState(false)

  // The photo of the link, looked for only on arrival
  const linkedPhoto = useRef(searchParams.get('photo'))
  const [photosPage, setPhotosPage] = useState(0)
  const [photosHasMore, setPhotosHasMore] = useState(false)
  const [loadingPhotos, setLoadingPhotos] = useState(false)

  useEffect(() => {
    let active = true
    setLoadError(null)
    const wanted = linkedPhoto.current
    // The photo she picked in the gallery may be past the first page (BUG-183): go on until it shows up
    const loadPhotos = async () => {
      let result = await getEventPhotosRequest(id)
      const items = [...result.items]
      while (wanted && result.hasMore && !items.some((p) => p.id === wanted)) {
        result = await getEventPhotosRequest(id, { page: result.page + 1 })
        items.push(...result.items.filter((item) => !items.some((p) => p.id === item.id)))
      }
      return { items, hasMore: result.hasMore, page: result.page }
    }
    Promise.all([getEventMemoryRequest(id), loadPhotos().catch(() => ({ items: [], hasMore: false, page: 0 }))])
      .then(([data, gallery]) => {
        if (!active) return
        setMemory(data)
        setPhotos(gallery.items)
        setPhotosHasMore(gallery.hasMore)
        setPhotosPage(gallery.page)
        // Her choice from the gallery, or the first photo if there is one
        setChosen((current) => (gallery.items.some((p) => p.id === current) ? current : gallery.items[0]?.id ?? null))
      })
      .catch((e) => active && setLoadError(e))
    return () => {
      active = false
    }
  }, [id, reload])

  const morePhotos = async () => {
    setLoadingPhotos(true)
    try {
      const result = await getEventPhotosRequest(id, { page: photosPage + 1 })
      setPhotos((prev) => [...prev, ...result.items.filter((item) => !prev.some((p) => p.id === item.id))])
      setPhotosHasMore(result.hasMore)
      setPhotosPage(result.page)
    } catch {
      // The button stays, to try again
    } finally {
      setLoadingPhotos(false)
    }
  }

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
    draw().catch((e) => active && setCardError(e.message || i18n.t('events.memoryCard.createError')))
    return () => {
      active = false
      if (url) URL.revokeObjectURL(url)
    }
  }, [memory, photo])

  const save = async () => {
    setSaveError('')
    setSaving(true)
    try {
      await saveMemoryCard(card.blob)
    } catch (e) {
      setSaveError(e.message)
    } finally {
      setSaving(false)
    }
  }

  const header = <PageHeader onBack={goBack} backLabel={t('eventMemory.back')} title={t('events.photos.memory')} />

  if (loadError) {
    return (
      <div className="event-memory">
        {header}
        <EmptyState
          title={loadError.status === 403 ? t('eventMemory.onlyWent') : t('eventMemory.loadError')}
          description={loadError.status === 403 ? null : loadError.message}
          action={loadError.status === 403
            ? <Button variant="outline" onClick={() => navigate(`/events/${encodeURIComponent(id)}`)}>{t('eventMemory.seeEvent')}</Button>
            : <Button variant="outline" onClick={() => setReload((n) => n + 1)}>{t('offline.retry')}</Button>}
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
            <img src={card.url} alt={t('eventMemory.cardAlt')} />
          ) : (
            !cardError && <Skeleton className="event-memory__skeleton" height="100%" />
          )}
          {cardError && <div className="event-memory__card-error"><FormError message={cardError} /></div>}
        </div>

        {photos.length > 0 && (
          <div className="event-memory__photos" role="radiogroup" aria-label={t('eventMemory.cardPhoto')}>
            <button
              type="button"
              role="radio"
              aria-checked={chosen === null}
              className="event-memory__photo event-memory__photo--none"
              onClick={() => setChosen(null)}
            >
              {t('eventMemory.noPhoto')}
            </button>
            {photos.map((p, index) => (
              <button
                key={p.id}
                type="button"
                role="radio"
                aria-checked={chosen === p.id}
                aria-label={t('eventMemory.photoN', { n: index + 1 })}
                className="event-memory__photo"
                onClick={() => setChosen(p.id)}
              >
                <img src={p.urls?.thumb || p.urls?.medium} alt="" />
              </button>
            ))}
            {photosHasMore && (
              <button
                type="button"
                className="event-memory__photo event-memory__photo--none"
                onClick={morePhotos}
                disabled={loadingPhotos}
                aria-busy={loadingPhotos}
              >
                {t('eventMemory.morePhotos')}
              </button>
            )}
          </div>
        )}

        <Button className="event-memory__share" onClick={save} loading={saving} disabled={!card || saving}>{t('eventMemory.save')}</Button>
        <FormError message={saveError} />
      </div>
    </div>
  )
}
