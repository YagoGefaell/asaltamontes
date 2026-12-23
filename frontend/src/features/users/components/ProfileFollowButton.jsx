import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { useAuth } from '../../auth/hooks/useAuth'
import { followUserRequest, unfollowUserRequest } from '../services/users.service'
import { useInvalidate } from '../../../lib/query/useInvalidate'
import '../../../shared/components/FollowUserButton.css'

/**
 * Follow button of another user's profile (T23a). It has three states: follow, requested (private profile waiting
 * for approval, tap to withdraw) and following. It waits for the server (no optimistic change) because the answer
 * decides which one it is. `outline` draws «Seguir» in outline: in a row it is not the action of the screen (T113).
 */
export default function ProfileFollowButton({ username, isFollowing = false, isFollowRequested = false, isPrivate = false, followLabel, outline = false, onChange }) {
  const { t } = useTranslation()
  const { incrementFollowing, decrementFollowing } = useAuth()
  const invalidate = useInvalidate()
  const [state, setState] = useState(isFollowing ? 'following' : isFollowRequested ? 'requested' : 'none')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')

  const click = async (event) => {
    event.currentTarget.blur()
    setBusy(true)
    setError('')
    try {
      if (state === 'none') {
        const result = await followUserRequest(username)
        const next = result?.status === 'REQUESTED' ? 'requested' : 'following'
        if (next === 'following') incrementFollowing()
        setState(next)
        onChange?.(next)
      } else {
        await unfollowUserRequest(username)
        if (state === 'following') decrementFollowing()
        setState('none')
        onChange?.('none')
      }
      // T36a: her counters and the other profile, wherever they are shown
      invalidate('follow', username)
    } catch (err) {
      setError(err?.message || (typeof err === 'string' ? err : t('common.actionError')))
    } finally {
      setBusy(false)
    }
  }

  const label = state === 'following' ? t('follow.following') : state === 'requested' ? t('follow.requested')
    : isPrivate ? t('follow.request') : (followLabel ?? t('follow.follow'))
  const action = state === 'following' ? 'unfollowLabel' : state === 'requested' ? 'cancelLabel' : isPrivate ? 'requestLabel' : 'followLabel'

  return (
    <div className="follow-user-button-container">
      <button
        type="button"
        className={`follow-user-button ${state === 'none' ? 'not-following' : 'following'}${outline ? ' follow-user-button--outline' : ''}`}
        onClick={click}
        disabled={busy}
        aria-label={t(`follow.${action}`, { username })}
      >
        {label}
      </button>
      {error && <p className="follow-user-error" role="alert">{error}</p>}
    </div>
  )
}
