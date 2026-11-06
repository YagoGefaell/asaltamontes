import { useState } from 'react'
import { Link } from 'react-router-dom'
import { useAuth } from '../../auth/hooks/useAuth'
import Avatar from '../../../shared/ui/Avatar'
import Button from '../../../shared/forms/Button'
import { decideFollowRequest } from '../services/users.service'
import './FollowRequestItem.css'

const RESULT_TEXT = { accepted: 'Solicitud confirmada', rejected: 'Solicitud eliminada', gone: 'Solicitud ya resuelta' }

/**
 * A person who asked to follow her private profile (T23a, T40b): «Confirmar» / «Eliminar». The row resolves in place:
 * loading and error inline, then a one-line result. Confirming counts one more follower for the session.
 */
export default function FollowRequestItem({ request, onResolved }) {
  const { incrementFollowers } = useAuth()
  const { username, fullName, profilePictureUrl } = request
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
      setError(err?.message || 'No se ha podido completar la acción')
    } finally {
      setBusy(null)
    }
  }

  return (
    <li className="fri">
      <Link to={`/users/${username}`} className="fri__who">
        <Avatar src={profilePictureUrl} name={name} size="md" />
        <span className="fri__text">
          <span className="fri__name">{name}</span>
          <span className="fri__username">@{username}</span>
        </span>
      </Link>
      {result ? (
        <p className="fri__result" role="status">{RESULT_TEXT[result]}</p>
      ) : (
        <div className="fri__buttons">
          <Button size="small" variant="primary" loading={busy === 'approve'} disabled={busy !== null} onClick={() => decide('approve')}
            aria-label={`Confirmar la solicitud de ${username}`}>
            Confirmar
          </Button>
          <Button size="small" variant="outline" loading={busy === 'reject'} disabled={busy !== null} onClick={() => decide('reject')}
            aria-label={`Eliminar la solicitud de ${username}`}>
            Eliminar
          </Button>
        </div>
      )}
      {error && <p className="fri__error" role="alert">{error}</p>}
    </li>
  )
}
