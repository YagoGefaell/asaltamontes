import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import Avatar from '../../../shared/ui/Avatar'
import { getFollowRequestsRequest } from '../services/users.service'
import './FollowRequestsRow.css'

/**
 * T40b: fixed first row of Notificaciones while somebody waits for an answer. The truth is the list of pending
 * requests (not the notifications), so it cannot show a request that was already resolved. Nothing when there are none.
 */
export default function FollowRequestsRow() {
  const [summary, setSummary] = useState({ total: 0, latest: null })

  useEffect(() => {
    let cancelled = false
    getFollowRequestsRequest(0, 1)
      .then((page) => { if (!cancelled) setSummary({ total: page.totalElements ?? 0, latest: page.content?.[0] ?? null }) })
      .catch(() => {})
    return () => { cancelled = true }
  }, [])

  const { total, latest } = summary
  if (!total || !latest) return null
  const who = latest.username
  const detail = total > 1 ? `${who} y ${total - 1} más` : who

  return (
    <Link to="/notifications/requests" className="frr" aria-label={`Solicitudes de seguimiento, ${total}: ${detail}`}>
      <Avatar src={latest.profilePictureUrl} name={latest.fullName || who} size="md" />
      <span className="frr__text">
        <span className="frr__title">Solicitudes de seguimiento</span>
        <span className="frr__detail">{detail}</span>
      </span>
      <span className="frr__count" aria-hidden="true">{total > 99 ? '99+' : total}</span>
      <span className="frr__arrow" aria-hidden="true">›</span>
    </Link>
  )
}
