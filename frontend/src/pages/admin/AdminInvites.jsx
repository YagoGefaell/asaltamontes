import { useEffect, useState } from 'react'
import { FiCheck, FiCopy } from 'react-icons/fi'
import { createInviteRequest, revokeInviteRequest } from '../../features/admin/services/admin.service.js'
import { useAdminInvites } from '../../features/admin/hooks/useAdminInvites.js'
import { INVITE_STATUS_LABELS, formatDate, inviteLink } from '../../features/admin/utils/inviteLabels.js'
import Button from '../../shared/forms/Button.jsx'
import FormError from '../../shared/forms/FormError.jsx'
import Input from '../../shared/forms/Input.jsx'
import BottomSheet from '../../shared/ui/BottomSheet.jsx'
import ConfirmSheet from '../../shared/ui/ConfirmSheet.jsx'
import EmptyState from '../../shared/ui/EmptyState.jsx'
import Skeleton from '../../shared/ui/Skeleton.jsx'
import LoadMore from '../../shared/ui/LoadMore'

const EXPIRY_OPTIONS = [
  { value: '', label: 'No caduca' },
  { value: '7', label: '7 días' },
  { value: '30', label: '30 días' },
  { value: '90', label: '90 días' },
]

function InviteRow({ invite, onRevoke }) {
  const used = invite.redeemedBy ?? []
  return (
    <li className="admin-row">
      <span className="admin-row__title">{invite.note || 'Sin nota'}</span>
      <span className="admin-row__meta">
        {invite.usedCount} de {invite.maxUses} {invite.maxUses === 1 ? 'uso' : 'usos'}
        {invite.expiresAt && ` · caduca el ${formatDate(invite.expiresAt)}`}
      </span>
      {used.length > 0 && (
        <span className="admin-row__meta">Usada por {used.map((u) => `@${u.username}`).join(', ')}</span>
      )}
      <span className="admin-row__status">{INVITE_STATUS_LABELS[invite.status] ?? invite.status}</span>
      {invite.status === 'ACTIVE' && (
        <div className="admin-invite__actions">
          <Button variant="ghost" size="small" onClick={() => onRevoke(invite)}>Revocar</Button>
        </div>
      )}
    </li>
  )
}

const COPIED_MS = 2500

/** The code is shown here once, right after creating it: the server only keeps its hash. */
function CreatedInvite({ created, onDone }) {
  const [copied, setCopied] = useState(false)
  const [copyError, setCopyError] = useState('')

  useEffect(() => {
    if (!copied) return undefined
    const timer = setTimeout(() => setCopied(false), COPIED_MS)
    return () => clearTimeout(timer)
  }, [copied])

  const copyLink = async () => {
    setCopyError('')
    try {
      await navigator.clipboard.writeText(inviteLink(created.code))
      setCopied(true)
    } catch {
      setCopied(false)
      setCopyError('No se ha podido copiar. Selecciona el código y cópialo a mano.')
    }
  }

  return (
    <>
      <p className="admin-invite__warning">Guárdalo ahora: no se volverá a mostrar.</p>
      <div className="admin-invite__code-box">
        <p
          className={`admin-invite__code${copied ? ' admin-invite__code--copied' : ''}`}
          data-testid="invite-code"
          aria-live="polite"
        >
          {copied ? 'Enlace copiado' : created.code}
        </p>
        <button
          type="button"
          className="admin-invite__copy"
          aria-label="Copiar enlace"
          title="Copiar enlace"
          onClick={copyLink}
        >
          {copied ? <FiCheck aria-hidden="true" /> : <FiCopy aria-hidden="true" />}
        </button>
      </div>
      <div className="admin-actions">
        <FormError message={copyError} />
        <Button variant="ghost" onClick={onDone}>Hecho</Button>
      </div>
    </>
  )
}

function InviteCreator({ open, onClose, onCreated }) {
  const [maxUses, setMaxUses] = useState('1')
  const [expiresInDays, setExpiresInDays] = useState('30')
  const [note, setNote] = useState('')
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState('')
  const [created, setCreated] = useState(null)

  const close = () => {
    if (created) onCreated()
    setCreated(null)
    setError('')
    setNote('')
    setMaxUses('1')
    setExpiresInDays('30')
    onClose()
  }

  const submit = async (event) => {
    event.preventDefault()
    const uses = Number.parseInt(maxUses, 10)
    if (!Number.isInteger(uses) || uses < 1 || uses > 1000) {
      setError('Los usos tienen que ser un número entre 1 y 1000.')
      return
    }
    setSaving(true)
    setError('')
    try {
      setCreated(await createInviteRequest({
        maxUses: uses,
        expiresInDays: expiresInDays ? Number.parseInt(expiresInDays, 10) : null,
        note,
      }))
    } catch {
      setError('No se ha podido crear la invitación. Inténtalo de nuevo.')
    } finally {
      setSaving(false)
    }
  }

  return (
    <BottomSheet open={open} title={created ? 'Invitación creada' : 'Nueva invitación'} onClose={close}>
      {created ? (
        <CreatedInvite created={created} onDone={close} />
      ) : (
        <form className="admin-invite__form" onSubmit={submit} noValidate>
          <Input
            id="invite-max-uses"
            label="Usos"
            type="number"
            inputMode="numeric"
            min="1"
            max="1000"
            value={maxUses}
            onChange={(e) => setMaxUses(e.target.value)}
          />
          <Input as="select" id="invite-expiry" label="Caducidad" value={expiresInDays} onChange={(e) => setExpiresInDays(e.target.value)}>
            {EXPIRY_OPTIONS.map((o) => <option key={o.value} value={o.value}>{o.label}</option>)}
          </Input>
          <Input
            id="invite-note"
            label="Nota (opcional)"
            placeholder="Grupo de Madrid"
            maxLength={200}
            value={note}
            onChange={(e) => setNote(e.target.value)}
          />
          <FormError message={error} />
          <Button type="submit" variant="primary" loading={saving}>Crear código</Button>
        </form>
      )}
    </BottomSheet>
  )
}

export default function AdminInvites({ creating, onCloseCreator }) {
  const { items, hasMore, loading, error, loadMore, reload } = useAdminInvites()
  const [toRevoke, setToRevoke] = useState(null)
  const [revoking, setRevoking] = useState(false)
  const [revokeError, setRevokeError] = useState('')

  const confirmRevoke = async () => {
    setRevoking(true)
    setRevokeError('')
    try {
      await revokeInviteRequest(toRevoke.id)
      setToRevoke(null)
      reload()
    } catch {
      setRevokeError('No se ha podido revocar. Inténtalo de nuevo.')
    } finally {
      setRevoking(false)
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
        <ul className="admin-list" aria-label="Cargando invitaciones">
          {[0, 1, 2].map((n) => (
            <li key={n} className="admin-row admin-row--skeleton">
              <Skeleton width="40%" height="1rem" />
              <Skeleton width="70%" height="0.875rem" />
            </li>
          ))}
        </ul>
      )}

      {!loading && !error && items.length === 0 && (
        <EmptyState title="Todavía no hay invitaciones" description="Crea una con el botón + y mándala por mensaje." />
      )}

      {items.length > 0 && (
        <ul className="admin-list">
          {items.map((invite) => (
            <InviteRow key={invite.id} invite={invite} onRevoke={(i) => { setRevokeError(''); setToRevoke(i) }} />
          ))}
        </ul>
      )}

      {hasMore && (
        <div className="admin-more">
          <LoadMore hasMore loading={loading} onLoadMore={loadMore} />
        </div>
      )}

      <InviteCreator open={creating} onClose={onCloseCreator} onCreated={reload} />

      <ConfirmSheet
        open={Boolean(toRevoke)}
        title="Revocar invitación"
        message="Nadie podrá crear una cuenta con este código. Las cuentas ya creadas no se tocan."
        confirmLabel="Revocar"
        destructive
        loading={revoking}
        error={revokeError}
        onConfirm={confirmRevoke}
        onCancel={() => setToRevoke(null)}
      />
    </>
  )
}
