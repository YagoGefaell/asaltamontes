import { useState } from 'react'
import { useAuth } from '../../auth/hooks/useAuth'
import { followUserRequest, unfollowUserRequest } from '../services/users.service'
import { useInvalidate } from '../../../lib/query/useInvalidate'
import '../../../shared/components/FollowUserButton.css'

/**
 * Follow button of another user's profile (T23a). It has three states: follow, requested (private profile waiting
 * for approval, tap to withdraw) and following. It waits for the server (no optimistic change) because the answer
 * decides which one it is. `outline` draws «Seguir» in outline: in a row it is not the action of the screen (T113).
 */
export default function ProfileFollowButton({ username, isFollowing = false, isFollowRequested = false, isPrivate = false, followLabel = 'Seguir', outline = false, onChange }) {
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
      setError(err?.message || (typeof err === 'string' ? err : 'No se ha podido completar la acción'))
    } finally {
      setBusy(false)
    }
  }

  const label = state === 'following' ? 'Siguiendo' : state === 'requested' ? 'Solicitado' : isPrivate ? 'Pedir seguir' : followLabel
  const action = state === 'following' ? 'Dejar de seguir a' : state === 'requested' ? 'Cancelar la solicitud a' : isPrivate ? 'Solicitar seguir a' : 'Seguir a'

  return (
    <div className="follow-user-button-container">
      <button
        type="button"
        className={`follow-user-button ${state === 'none' ? 'not-following' : 'following'}${outline ? ' follow-user-button--outline' : ''}`}
        onClick={click}
        disabled={busy}
        aria-label={`${action} ${username}`}
      >
        {label}
      </button>
      {error && <p className="follow-user-error" role="alert">{error}</p>}
    </div>
  )
}
