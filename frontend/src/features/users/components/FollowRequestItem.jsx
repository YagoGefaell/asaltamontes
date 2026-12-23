import { useState } from 'react'
import { Link } from 'react-router-dom'
import { useTranslation } from 'react-i18next'
import { useAuth } from '../../auth/hooks/useAuth'
import Avatar from '../../../shared/ui/Avatar'
import Button from '../../../shared/forms/Button'
import { formatAge } from '../../notifications/utils/notificationText'
import { decideFollowRequest } from '../services/users.service'
import './FollowRequestItem.css'

/**
 * A person who asked to follow her private profile (T23a, T40b): «Aceptar» / «Rechazar». The row resolves in place:
 * loading and error inline, then a one-line result. Accepting counts one more follower for the session.
 */
export default function FollowRequestItem({ request, onResolved }) {
  const { t } = useTranslation()
  const { incrementFollowers } = useAuth()
  const { username, fullName, profilePictureUrl, createdAt } = request
  const name = fullName || username
  const [busy, setBusy] = useState(null)
  const [result, setResult] = useState(null)
  const [error, setError] = useState('')

  const decide = async (decision) => {
    setBusy(decision)
    setError('')
    try {
      const done = await decideFollowRequest(username, decision)
      if (decision === 'approve' && done) incrementFollowers()
      setResult(done ? (decision === 'approve' ? 'accepted' : 'rejected') : 'gone')
      onResolved?.(username)
    } catch (err) {
      setError(err?.message || t('common.actionError'))
    } finally {
      setBusy(null)
    }
  }

  return (
    <li className="fri">
      <Link to={`/users/${username}`} className="fri__who">
        <Avatar src={profilePictureUrl} name={name} size="sm" />
        <span className="fri__text">
          <span className="fri__name">{t('followRequests.wantsToFollow', { name })}</span>
          <span className="fri__detail">@{username}{createdAt ? ` · ${formatAge(createdAt)}` : ''}</span>
        </span>
      </Link>
      {result ? (
        <p className="fri__result" role="status">{t(`followRequests.result.${result}`)}</p>
      ) : (
        <div className="fri__buttons">
          <Button size="small" variant="primary" loading={busy === 'approve'} disabled={busy !== null} onClick={() => decide('approve')}
            aria-label={t('followRequests.acceptLabel', { username })}>
            {t('followRequests.accept')}
          </Button>
          <Button size="small" variant="outline" loading={busy === 'reject'} disabled={busy !== null} onClick={() => decide('reject')}
            aria-label={t('followRequests.rejectLabel', { username })}>
            {t('followRequests.reject')}
          </Button>
        </div>
      )}
      {error && <p className="fri__error" role="alert">{error}</p>}
    </li>
  )
}
