import { useEffect, useRef, useState } from 'react'
import Avatar from '../../../shared/ui/Avatar'
import FormError from '../../../shared/forms/FormError'
import LoadMore from '../../../shared/ui/LoadMore'
import { getEventAttendeesRequest, markAttendanceRequest } from '../services/events.service.js'
import './WhoWentList.css'
import { useTranslation } from 'react-i18next'

/**
 * «¿Quién fue?» (T79b, D-063.2): the organizer (or the captains of a signed event) marks or corrects, for 7 days after
 * the celebration, whether each person going was there. Her mark wins over the answer of each one.
 */
export default function WhoWentList({ event, onChanged }) {
  const { t } = useTranslation()
  const [people, setPeople] = useState([])
  const [page, setPage] = useState(0)
  const [hasMore, setHasMore] = useState(false)
  const [loadingMore, setLoadingMore] = useState(false)
  const [loadMoreFailed, setLoadMoreFailed] = useState(false)
  const [saving, setSaving] = useState(null)
  const [error, setError] = useState('')
  const open = event.canMarkAttendance && event.attendanceOpen
  // BUG-232 (as BUG-195): each reload from the first page starts a new generation; a «Cargar más» from an older one is dropped
  const requestRef = useRef(0)

  useEffect(() => {
    const requestId = ++requestRef.current
    if (!open) return
    setLoadingMore(false)
    setLoadMoreFailed(false)
    getEventAttendeesRequest(event.id, { status: 'GOING', page: 0 })
      .then((result) => {
        if (requestId !== requestRef.current) return
        setPeople(result.items)
        setHasMore(result.hasMore)
        setPage(0)
      })
      .catch((e) => requestId === requestRef.current && setError(e.message))
  }, [event.id, open])

  if (!open) return null

  const loadMore = async () => {
    if (loadingMore) return
    const requestId = requestRef.current
    setLoadingMore(true)
    setLoadMoreFailed(false)
    try {
      const result = await getEventAttendeesRequest(event.id, { status: 'GOING', page: page + 1 })
      if (requestId !== requestRef.current) return
      // Someone leaving between pages shifts the offset: one row per person
      setPeople((prev) => {
        const seen = new Set(prev.map((person) => person.username))
        return [...prev, ...result.items.filter((person) => !seen.has(person.username))]
      })
      setHasMore(result.hasMore)
      setPage(result.page)
    } catch {
      if (requestId === requestRef.current) setLoadMoreFailed(true)
    } finally {
      if (requestId === requestRef.current) setLoadingMore(false)
    }
  }

  const mark = async (person, attended) => {
    setSaving(person.username)
    setError('')
    try {
      await markAttendanceRequest(event.id, person.username, attended)
      setPeople((prev) => prev.map((p) => (p.username === person.username ? { ...p, attended } : p)))
      onChanged?.()
    } catch (e) {
      setError(e.message)
    } finally {
      setSaving(null)
    }
  }

  return (
    <section className="event-detail__section who-went" aria-labelledby="who-went-title">
      <h2 id="who-went-title" className="event-detail__section-title">{t('events.whoWent.title')}</h2>
      <p className="who-went__hint">{t('events.whoWent.hint')}</p>
      <ul className="who-went__list">
        {people.map((person) => {
          const name = person.fullName || person.username
          return (
            <li key={person.username} className="who-went__row">
              <Avatar src={person.profilePictureUrl} name={name} size="sm" />
              <span className="who-went__name">{name}</span>
              <div className="who-went__choice" role="group" aria-label={t('events.whoWent.label', { name })}>
                {[[true, t('events.whoWent.went')], [false, t('events.whoWent.didNotGo')]].map(([value, label]) => (
                  <button
                    key={label}
                    type="button"
                    className={`who-went__option${person.attended === value ? ' is-selected' : ''}`}
                    aria-pressed={person.attended === value}
                    disabled={saving === person.username}
                    onClick={() => mark(person, value)}
                  >
                    {label}
                  </button>
                ))}
              </div>
            </li>
          )
        })}
      </ul>
      <FormError message={loadMoreFailed ? t('events.whoWent.moreError') : ''} />
      <LoadMore hasMore={hasMore} loading={loadingMore} onLoadMore={loadMore} label={loadMoreFailed ? t('offline.retry') : undefined} />
      <FormError message={error} />
    </section>
  )
}
