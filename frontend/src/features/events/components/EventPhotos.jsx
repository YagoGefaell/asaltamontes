import { useEffect, useRef, useState } from 'react'
import { Link } from 'react-router-dom'
import { FaCamera, FaTimes } from 'react-icons/fa'
import Button from '../../../shared/forms/Button'
import FormError from '../../../shared/forms/FormError'
import ConfirmSheet from '../../../shared/ui/ConfirmSheet'
import LoadMore from '../../../shared/ui/LoadMore'
import { MEDIA_PURPOSE, uploadImage, validateImageFile } from '../../media/services/media.service.js'
import {
  EVENT_PHOTOS_MAX, addEventPhotoRequest, deleteEventPhotoRequest, getEventPhotosRequest,
} from '../services/eventPhotos.service.js'
import './EventPhotos.css'

/**
 * T89b (P5): the photos of an event, only for whoever went (`myAttended`). She adds hers (up to 10), removes hers (or
 * any, as who marks the attendance) and makes the «Recuerdo» card. A photo never says who uploaded it.
 */
export default function EventPhotos({ event }) {
  const went = event.myAttended === true
  const canModerate = Boolean(event.canMarkAttendance)
  const inputRef = useRef(null)
  const [photos, setPhotos] = useState([])
  const [page, setPage] = useState(0)
  const [hasMore, setHasMore] = useState(false)
  const [loadingMore, setLoadingMore] = useState(false)
  const [uploading, setUploading] = useState(0)
  const [error, setError] = useState('')
  const [deleting, setDeleting] = useState(null)
  const [deleteBusy, setDeleteBusy] = useState(false)
  const [deleteError, setDeleteError] = useState('')

  useEffect(() => {
    if (!went) return undefined
    let active = true
    getEventPhotosRequest(event.id)
      .then((result) => {
        if (!active) return
        setPhotos(result.items)
        setHasMore(result.hasMore)
        setPage(0)
      })
      .catch((e) => active && setError(e.message))
    return () => {
      active = false
    }
  }, [event.id, went])

  if (!went) return null

  const mineCount = photos.filter((photo) => photo.mine).length
  const room = EVENT_PHOTOS_MAX - mineCount - uploading

  const loadMore = async () => {
    setLoadingMore(true)
    try {
      const result = await getEventPhotosRequest(event.id, { page: page + 1 })
      setPhotos((prev) => [...prev, ...result.items.filter((item) => !prev.some((p) => p.id === item.id))])
      setHasMore(result.hasMore)
      setPage(result.page)
    } catch {
      setHasMore(false)
    } finally {
      setLoadingMore(false)
    }
  }

  const upload = async (file) => {
    setUploading((n) => n + 1)
    try {
      const media = await uploadImage(file, MEDIA_PURPOSE.EVENT_PHOTO)
      const photo = await addEventPhotoRequest(event.id, media.id)
      setPhotos((prev) => [photo, ...prev])
    } catch (e) {
      setError(e.message)
    } finally {
      setUploading((n) => n - 1)
    }
  }

  const handleFiles = (e) => {
    const files = Array.from(e.target.files || [])
    e.target.value = ''
    setError('')
    if (files.length > room) setError(`Máximo ${EVENT_PHOTOS_MAX} fotos tuyas por quedada`)
    files.slice(0, Math.max(room, 0)).forEach((file) => {
      const invalid = validateImageFile(file)
      if (invalid) setError(invalid)
      else upload(file)
    })
  }

  const closeDelete = () => {
    if (deleteBusy) return
    setDeleting(null)
    setDeleteError('')
  }

  const confirmDelete = async () => {
    setDeleteBusy(true)
    setDeleteError('')
    try {
      await deleteEventPhotoRequest(event.id, deleting.id)
      setPhotos((prev) => prev.filter((photo) => photo.id !== deleting.id))
      setDeleting(null)
    } catch (e) {
      setDeleteError(e.message)
    } finally {
      setDeleteBusy(false)
    }
  }

  const memoryPath = (photo) => `/events/${encodeURIComponent(event.id)}/memory${photo ? `?photo=${encodeURIComponent(photo.id)}` : ''}`

  return (
    <section className="event-detail__section event-photos" aria-labelledby="event-photos-title">
      <h2 id="event-photos-title" className="event-detail__section-title">Fotos</h2>
      {(photos.length > 0 || uploading > 0) && (
        <ul className="event-photos__grid">
          {Array.from({ length: uploading }, (_, index) => (
            <li key={`uploading-${index}`} className="event-photos__item event-photos__item--pending" role="progressbar" aria-label="Subiendo foto" />
          ))}
          {photos.map((photo) => (
            <li key={photo.id} className="event-photos__item">
              <Link to={memoryPath(photo)} className="event-photos__open" aria-label="Crear recuerdo con esta foto">
                <img src={photo.urls?.thumb || photo.urls?.medium} alt="" loading="lazy" />
              </Link>
              {(photo.mine || canModerate) && (
                <button type="button" className="event-photos__remove" onClick={() => setDeleting(photo)} aria-label="Borrar foto">
                  <span aria-hidden="true"><FaTimes /></span>
                </button>
              )}
            </li>
          ))}
        </ul>
      )}
      <LoadMore hasMore={hasMore} loading={loadingMore} onLoadMore={loadMore} />
      <input ref={inputRef} type="file" accept="image/*" multiple hidden data-testid="event-photos-input" onChange={handleFiles} />
      <div className="event-photos__actions">
        <Button variant="outline" size="small" onClick={() => inputRef.current?.click()} disabled={room <= 0}>
          <FaCamera aria-hidden="true" /> Añadir fotos
        </Button>
        <Link to={memoryPath(null)} className="btn outline small event-photos__memory">Crear recuerdo</Link>
      </div>
      <FormError message={error} />

      <ConfirmSheet
        open={Boolean(deleting)}
        title="Borrar foto"
        message="Se borrará de la quedada. No se puede deshacer."
        confirmLabel="Borrar"
        cancelLabel="Volver"
        destructive
        loading={deleteBusy}
        error={deleteError}
        onConfirm={confirmDelete}
        onCancel={closeDelete}
      />
    </section>
  )
}
