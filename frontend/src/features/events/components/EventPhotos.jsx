import { useEffect, useRef, useState } from 'react'
import { Link } from 'react-router-dom'
import { FaTimes } from 'react-icons/fa'
import Button from '../../../shared/forms/Button'
import FormError from '../../../shared/forms/FormError'
import ConfirmSheet from '../../../shared/ui/ConfirmSheet'
import LoadMore from '../../../shared/ui/LoadMore'
import { MEDIA_PURPOSE, uploadImage, validateImageFile } from '../../media/services/media.service.js'
import {
  EVENT_PHOTOS_MAX, EVENT_PHOTOS_PAGE_SIZE, addEventPhotoRequest, deleteEventPhotoRequest, getEventPhotosRequest,
} from '../services/eventPhotos.service.js'
import './EventPhotos.css'
import { useTranslation } from 'react-i18next'

/**
 * T89b (P5): the photos of an event, only for whoever went (`myAttended`). She adds hers (up to 10), removes hers (or
 * any, as who marks the attendance) and opens «Compartir recuerdo», the card to save and share. A photo never says who uploaded it.
 */
export default function EventPhotos({ event }) {
  const { t } = useTranslation()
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
  const [moreError, setMoreError] = useState('')
  // The server said she already has the most (her photos may be in pages not loaded, BUG-185)
  const [full, setFull] = useState(false)
  // Bumped per event, so a late page of the previous one is dropped (BUG-184)
  const generation = useRef(0)
  // Photos taken out minus added since the last page: the server rows moved up by that many (BUG-184)
  const shift = useRef(0)

  useEffect(() => {
    if (!went) return undefined
    let active = true
    generation.current += 1
    shift.current = 0
    getEventPhotosRequest(event.id)
      .then((result) => {
        if (!active) return
        setPhotos(result.items)
        setHasMore(result.hasMore)
        setPage(0)
        setLoadingMore(false)
        setMoreError('')
        setFull(false)
      })
      .catch((e) => active && setError(e.message))
    return () => {
      active = false
    }
  }, [event.id, went])

  if (!went) return null

  const mineCount = photos.filter((photo) => photo.mine).length
  const room = full ? 0 : EVENT_PHOTOS_MAX - mineCount - uploading

  const loadMore = async () => {
    const current = generation.current
    setLoadingMore(true)
    setMoreError('')
    try {
      // After deleting, the first rows of the next page are now at the end of the loaded ones: ask for those again
      const back = shift.current > 0 ? Math.ceil(shift.current / EVENT_PHOTOS_PAGE_SIZE) : 0
      const items = []
      let result = null
      for (let p = Math.max(page + 1 - back, 0); p <= page + 1; p += 1) {
        result = await getEventPhotosRequest(event.id, { page: p })
        if (current !== generation.current) return
        items.push(...result.items)
      }
      shift.current = 0
      setPhotos((prev) => [...prev, ...items.filter((item, i) => !prev.some((p) => p.id === item.id)
        && items.findIndex((other) => other.id === item.id) === i)])
      setHasMore(result.hasMore)
      setPage(result.page)
    } catch (e) {
      if (current === generation.current) setMoreError(e.message)
    } finally {
      if (current === generation.current) setLoadingMore(false)
    }
  }

  const upload = async (file) => {
    setUploading((n) => n + 1)
    try {
      const media = await uploadImage(file, MEDIA_PURPOSE.EVENT_PHOTO)
      const photo = await addEventPhotoRequest(event.id, media.id)
      shift.current -= 1
      setPhotos((prev) => [photo, ...prev])
    } catch (e) {
      if (e.status === 409) setFull(true)
      setError(e.message)
    } finally {
      setUploading((n) => n - 1)
    }
  }

  const handleFiles = (e) => {
    const files = Array.from(e.target.files || [])
    e.target.value = ''
    setError('')
    if (files.length > room) setError(t('events.photos.max', { max: EVENT_PHOTOS_MAX }))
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
      shift.current += 1
      setPhotos((prev) => prev.filter((photo) => photo.id !== deleting.id))
      if (deleting.mine) setFull(false)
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
      <h2 id="event-photos-title" className="event-detail__section-title">{t('events.photos.title')}</h2>
      {(photos.length > 0 || uploading > 0) && (
        <ul className="event-photos__grid">
          {Array.from({ length: uploading }, (_, index) => (
            <li key={`uploading-${index}`} className="event-photos__item event-photos__item--pending" role="progressbar" aria-label={t('events.photos.uploading')} />
          ))}
          {photos.map((photo) => (
            <li key={photo.id} className="event-photos__item">
              <Link to={memoryPath(photo)} className="event-photos__open" aria-label={t('events.photos.memoryWith')}>
                <img src={photo.urls?.thumb || photo.urls?.medium} alt="" loading="lazy" />
              </Link>
              {(photo.mine || canModerate) && (
                <button type="button" className="event-photos__remove" onClick={() => setDeleting(photo)} aria-label={t('events.photos.delete')}>
                  <span aria-hidden="true"><FaTimes /></span>
                </button>
              )}
            </li>
          ))}
        </ul>
      )}
      {moreError ? (
        // Not LoadMore: its observer would ask again and again while the end is in view
        <div className="event-photos__more-error">
          <FormError message={moreError} />
          <Button variant="ghost" onClick={loadMore} loading={loadingMore}>{t('offline.retry')}</Button>
        </div>
      ) : (
        <LoadMore hasMore={hasMore} loading={loadingMore} onLoadMore={loadMore} />
      )}
      <input ref={inputRef} type="file" accept="image/*" multiple hidden data-testid="event-photos-input" onChange={handleFiles} />
      <div className="event-photos__actions">
        <Button variant="secondary" onClick={() => inputRef.current?.click()} disabled={room <= 0}>{t('events.photos.add')}</Button>
        <Link to={memoryPath(null)} className="btn secondary medium event-photos__memory">{t('events.photos.memory')}</Link>
      </div>
      <FormError message={error} />

      <ConfirmSheet
        open={Boolean(deleting)}
        title={t('events.photos.delete')}
        message={t('events.photos.deleteText')}
        confirmLabel={t('events.photos.deleteConfirm')}
        cancelLabel={t('events.back')}
        destructive
        loading={deleteBusy}
        error={deleteError}
        onConfirm={confirmDelete}
        onCancel={closeDelete}
      />
    </section>
  )
}
