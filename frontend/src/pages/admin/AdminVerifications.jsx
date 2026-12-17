import { useState } from 'react'
import { useAdminVerifications } from '../../features/admin/hooks/useAdminVerifications.js'
import {
  approveVerificationRequest,
  rejectVerificationRequest,
  renameCommunityRequest,
  unverifyCommunityRequest,
} from '../../features/admin/services/verification.service.js'
import { formatDate } from '../../features/admin/utils/inviteLabels.js'
import Button from '../../shared/forms/Button.jsx'
import Input from '../../shared/forms/Input.jsx'
import FormError from '../../shared/forms/FormError.jsx'
import ConfirmSheet from '../../shared/ui/ConfirmSheet.jsx'
import EmptyState from '../../shared/ui/EmptyState.jsx'
import SectionCard from '../../shared/ui/SectionCard.jsx'
import Skeleton from '../../shared/ui/Skeleton.jsx'
import LoadMore from '../../shared/ui/LoadMore'
import AdminMergeCommunities from './AdminMergeCommunities.jsx'
import AdminOwnerRuleWarnings from './AdminOwnerRuleWarnings.jsx'

const NOTE_MAX = 500
const isWebLink = (link) => /^https?:\/\/\S+$/i.test(link ?? '')

function RequestRow({ request, onApprove, onReject, busy, error }) {
  const { community } = request
  const members = `${community.memberCount} ${community.memberCount === 1 ? 'miembro' : 'miembros'}`
  return (
    <li className="admin-row">
      <span className="admin-row__title">{community.name}</span>
      <span className="admin-row__meta">
        {[community.city, members].filter(Boolean).join(' · ')}
      </span>
      <span className="admin-row__meta">
        Solicitada por @{request.requesterUsername ?? 'cuenta eliminada'} el {formatDate(request.createdAt)}
      </span>
      <p className="admin-text">{request.reason}</p>
      {request.link && (
        isWebLink(request.link)
          ? <a className="admin-verification__link" href={request.link} target="_blank" rel="noopener noreferrer">{request.link}</a>
          : <span className="admin-text">{request.link}</span>
      )}
      {error && <p className="admin-verification__error" role="alert">{error}</p>}
      <div className="admin-verification__actions">
        <Button variant="primary" size="small" loading={busy} onClick={() => onApprove(request)}>Aprobar</Button>
        <Button variant="secondary" size="small" disabled={busy} onClick={() => onReject(request)}>Rechazar</Button>
      </div>
    </li>
  )
}

/** T75 (D-077): renames a community from the panel; unlike a rename by its owner, the seal stays. */
function RenameCard() {
  const [slug, setSlug] = useState('')
  const [name, setName] = useState('')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [done, setDone] = useState('')

  const rename = async () => {
    setBusy(true)
    setError('')
    try {
      await renameCommunityRequest(slug.trim(), name.trim())
      setDone(name.trim())
      setSlug('')
      setName('')
    } catch (err) {
      setError(err.status === 404 ? 'No existe ninguna comunidad con ese identificador.'
        : err.status === 409 ? 'Ya existe una comunidad con ese nombre.'
          : 'No se ha podido renombrar. Inténtalo de nuevo.')
    } finally {
      setBusy(false)
    }
  }

  return (
    <SectionCard title="Renombrar una comunidad" className="admin-verification__unverify">
      <p className="admin-row__meta">Mantiene el sello. El identificador no cambia.</p>
      <Input id="rename-slug" label="Comunidad a renombrar (identificador)" value={slug} autoCapitalize="none" autoCorrect="off"
        onChange={(event) => { setSlug(event.target.value); setDone('') }} />
      <Input id="rename-name" label="Nombre nuevo" value={name} maxLength={100}
        onChange={(event) => { setName(event.target.value); setDone('') }} />
      {done && <p className="admin-row__meta">Ahora se llama «{done}».</p>}
      <FormError message={error} />
      <Button variant="secondary" loading={busy} disabled={!slug.trim() || !name.trim()} onClick={rename}>Renombrar</Button>
    </SectionCard>
  )
}

/** Removes a seal by hand, for a mistaken approval (T33 rule 7). */
function UnverifyCard() {
  const [slug, setSlug] = useState('')
  const [confirming, setConfirming] = useState(false)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [done, setDone] = useState('')

  const confirm = async () => {
    setBusy(true)
    setError('')
    try {
      await unverifyCommunityRequest(slug.trim())
      setDone(slug.trim())
      setSlug('')
      setConfirming(false)
    } catch (err) {
      setError(err.status === 404 ? 'No existe ninguna comunidad con ese identificador.'
        : err.status === 409 ? 'Esa comunidad no está verificada.'
          : 'No se ha podido retirar el sello. Inténtalo de nuevo.')
    } finally {
      setBusy(false)
    }
  }

  return (
    <SectionCard title="Retirar un sello" className="admin-verification__unverify">
      <Input
        id="unverify-slug"
        label="Identificador de la comunidad"
        value={slug}
        autoCapitalize="none"
        autoCorrect="off"
        onChange={(event) => { setSlug(event.target.value); setDone('') }}
      />
      {done && <p className="admin-row__meta">Se ha retirado el sello a «{done}».</p>}
      <Button variant="secondary" disabled={!slug.trim()} onClick={() => { setError(''); setConfirming(true) }}>
        Retirar sello
      </Button>
      <ConfirmSheet
        open={confirming}
        title="Retirar el sello"
        message={`La comunidad «${slug.trim()}» dejará de estar verificada. Podrá volver a solicitarlo.`}
        confirmLabel="Retirar"
        destructive
        loading={busy}
        error={error}
        onConfirm={confirm}
        onCancel={() => { if (!busy) setConfirming(false) }}
      />
    </SectionCard>
  )
}

export default function AdminVerifications() {
  const { items, hasMore, loading, error, loadMore, reload, remove } = useAdminVerifications()
  const [busyId, setBusyId] = useState(null)
  const [rowError, setRowError] = useState({})
  const [rejecting, setRejecting] = useState(null)
  const [note, setNote] = useState('')
  const [rejectError, setRejectError] = useState('')
  const [rejectBusy, setRejectBusy] = useState(false)

  const setError = (id, message) => setRowError((current) => ({ ...current, [id]: message }))

  const approve = async (request) => {
    setBusyId(request.id)
    setError(request.id, '')
    try {
      await approveVerificationRequest(request.id)
      remove(request.id)
    } catch (err) {
      setError(request.id, err.status === 409
        ? 'Esta solicitud ya estaba resuelta. Recarga la lista.'
        : 'No se ha podido aprobar. Inténtalo de nuevo.')
    } finally {
      setBusyId(null)
    }
  }

  const openReject = (request) => {
    setRejecting(request)
    setNote('')
    setRejectError('')
  }

  const confirmReject = async () => {
    if (!note.trim()) {
      setRejectError('Escribe el motivo: lo verá la propietaria.')
      return
    }
    setRejectBusy(true)
    setRejectError('')
    try {
      await rejectVerificationRequest(rejecting.id, note)
      remove(rejecting.id)
      setRejecting(null)
    } catch (err) {
      setRejectError(err.status === 409
        ? 'Esta solicitud ya estaba resuelta. Recarga la lista.'
        : 'No se ha podido rechazar. Inténtalo de nuevo.')
    } finally {
      setRejectBusy(false)
    }
  }

  return (
    <>
      {error && (
        <div className="admin-error" role="alert">
          <p>{error}</p>
          <Button variant="ghost" onClick={reload}>Reintentar</Button>
        </div>
      )}

      {loading && items.length === 0 && (
        <ul className="admin-list" aria-label="Cargando solicitudes">
          {[0, 1, 2].map((n) => (
            <li key={n} className="admin-row admin-row--skeleton">
              <Skeleton width="40%" height="1rem" />
              <Skeleton width="70%" height="0.875rem" />
            </li>
          ))}
        </ul>
      )}

      {!loading && !error && items.length === 0 && (
        <EmptyState title="No hay solicitudes pendientes" description="Cuando una propietaria pida el sello, aparecerá aquí." />
      )}

      {items.length > 0 && (
        <ul className="admin-list">
          {items.map((request) => (
            <RequestRow
              key={request.id}
              request={request}
              busy={busyId === request.id}
              error={rowError[request.id]}
              onApprove={approve}
              onReject={openReject}
            />
          ))}
        </ul>
      )}

      {hasMore && (
        <div className="admin-more">
          <LoadMore hasMore loading={loading} onLoadMore={loadMore} />
        </div>
      )}

      <AdminOwnerRuleWarnings />
      <RenameCard />
      <AdminMergeCommunities />
      <UnverifyCard />

      <ConfirmSheet
        open={Boolean(rejecting)}
        title="Rechazar solicitud"
        message={rejecting ? `Dile a la propietaria de «${rejecting.community.name}» por qué no se verifica.` : ''}
        confirmLabel="Rechazar"
        destructive
        loading={rejectBusy}
        error={rejectError}
        onConfirm={confirmReject}
        onCancel={() => { if (!rejectBusy) setRejecting(null) }}
      >
        <Input
          as="textarea"
          id="reject-note"
          label="Motivo"
          rows="3"
          maxLength={NOTE_MAX}
          value={note}
          onChange={(event) => setNote(event.target.value)}
        />
      </ConfirmSheet>
    </>
  )
}

