import { useCallback, useEffect, useState } from 'react'
import { useParams } from 'react-router-dom'
import {
  designateCaptainRequest,
  getCaptainsRequest,
  getRoleLogRequest,
  removeCaptainRequest,
  transferOwnershipRequest,
} from '../../features/admin/services/coordinators.service.js'
import StaffMenu from '../../features/admin/components/StaffMenu.jsx'
import { formatDay } from '../../features/admin/utils/adminLabels.js'
import { useAuth } from '../../features/auth/hooks/useAuth.js'
import Button from '../../shared/forms/Button.jsx'
import FormError from '../../shared/forms/FormError.jsx'
import Input from '../../shared/forms/Input.jsx'
import useBack from '../../shared/hooks/useBack'
import Avatar from '../../shared/ui/Avatar.jsx'
import ConfirmSheet from '../../shared/ui/ConfirmSheet.jsx'
import EmptyNote from '../../shared/ui/EmptyNote.jsx'
import LoadMore from '../../shared/ui/LoadMore'
import PageHeader from '../../shared/ui/PageHeader.jsx'
import { OverflowMenu, PopoverMenuItem } from '../../shared/ui/PopoverMenu.jsx'
import Skeleton from '../../shared/ui/Skeleton.jsx'
import { UserName } from '../../shared/ui/VerifiedBadge.jsx'
import './Admin.css'
import './AdminTiles.css'

const ROLE_LABELS = { OWNER: 'Propietaria', MODERATOR: 'Moderadora' }
const LOG_LABELS = {
  PROMOTE: 'nombró moderadora a',
  DEMOTE: 'quitó de moderadora a',
  TRANSFER_OWNERSHIP: 'pasó la propiedad a',
}

const at = (username) => (username ? `@${username}` : 'una cuenta eliminada')

function errorText(err, fallback) {
  if (err?.status === 404) return 'Esa usuaria no es miembro de la comunidad.'
  if (err?.status === 403) return 'No tienes permiso para hacer esto.'
  if (err?.status === 409 && err.message) return err.message
  return fallback
}

function CaptainRow({ captain, verified, onDesignate, onAsk }) {
  const [open, setOpen] = useState(false)
  const name = captain.fullName || captain.username
  const flags = [ROLE_LABELS[captain.role] ?? captain.role]
  if (captain.association) flags.push('Cuenta de la asociación')
  else if (captain.designated) flags.push('Designada')
  const moderator = captain.role === 'MODERATOR'
  const canAct = verified && (!captain.designated || moderator)

  return (
    <li className="admin-user">
      <Avatar src={captain.profilePictureUrl} name={name} size="md" />
      <span className="admin-user__body">
        <span className="admin-user__name">{name}</span>
        <span className="admin-user__meta">@{captain.username} · {flags.join(' · ')}</span>
      </span>
      {canAct && (
        <OverflowMenu label={`Opciones de @${captain.username}`} buttonClassName="admin-captain__menu" open={open} onOpenChange={setOpen}>
          {!captain.designated && (
            <PopoverMenuItem onClick={() => onDesignate(captain.username)}>Designar coordinadora</PopoverMenuItem>
          )}
          {moderator && <PopoverMenuItem onClick={() => onAsk('owner', captain)}>Hacer propietaria</PopoverMenuItem>}
          {moderator && <PopoverMenuItem danger onClick={() => onAsk('remove', captain)}>Retirar de capitana</PopoverMenuItem>}
        </OverflowMenu>
      )}
    </li>
  )
}

/**
 * «Capitanas» of a community in the panel (T76, D-061 read with D-077). The administration designates coordinators,
 * removes captains and gives the ownership away keeping the seal; below, the changes of role the captains made. Nothing
 * here changes what members see: there is no «Coordinadora» label in the app.
 */
export default function AdminCommunityCaptains() {
  const { slug } = useParams()
  const goBack = useBack('/admin/verifications')
  const { isStaffAccount } = useAuth()
  const [data, setData] = useState(null)
  const [loadError, setLoadError] = useState('')
  const [username, setUsername] = useState('')
  const [designating, setDesignating] = useState(false)
  const [formError, setFormError] = useState('')
  const [rowError, setRowError] = useState('')
  const [asking, setAsking] = useState(null) // { kind: 'owner' | 'remove', captain }
  const [busy, setBusy] = useState(false)
  const [askError, setAskError] = useState('')
  const [log, setLog] = useState({ items: [], nextBefore: null, loading: true, error: '' })

  const load = useCallback(async () => {
    try {
      setData(await getCaptainsRequest(slug))
      setLoadError('')
    } catch (err) {
      setLoadError(err.status === 404 ? 'Esta comunidad no existe.'
        : err.status === 403 ? 'No tienes acceso a esta sección.' : 'No se han podido cargar las capitanas.')
    }
  }, [slug])

  // Only sets state once the answer is in; «Cargar más» marks the loading first
  const loadLog = useCallback(async (before) => {
    try {
      const page = await getRoleLogRequest(slug, { before })
      setLog((current) => ({
        items: before ? [...current.items, ...page.items] : page.items,
        nextBefore: page.nextBefore,
        loading: false,
        error: '',
      }))
    } catch {
      setLog((current) => ({ ...current, loading: false, error: 'No se ha podido cargar el registro.' }))
    }
  }, [slug])

  useEffect(() => {
    load()
    loadLog()
  }, [load, loadLog])

  const designate = async (target, fromForm) => {
    if (fromForm) setDesignating(true)
    setFormError('')
    setRowError('')
    try {
      await designateCaptainRequest(slug, target)
      if (fromForm) setUsername('')
      await load()
    } catch (err) {
      const message = errorText(err, 'No se ha podido designar. Inténtalo de nuevo.')
      if (fromForm) setFormError(message)
      else setRowError(message)
    } finally {
      if (fromForm) setDesignating(false)
    }
  }

  const ask = (kind, captain) => {
    setAskError('')
    setAsking({ kind, captain })
  }

  const confirm = async () => {
    setBusy(true)
    setAskError('')
    try {
      if (asking.kind === 'owner') await transferOwnershipRequest(slug, asking.captain.username)
      else await removeCaptainRequest(slug, asking.captain.username)
      setAsking(null)
      await load()
    } catch (err) {
      setAskError(errorText(err, 'No se ha podido guardar. Inténtalo de nuevo.'))
    } finally {
      setBusy(false)
    }
  }

  const owner = data?.captains.find((captain) => captain.role === 'OWNER')

  return (
    <div className="admin-page">
      <PageHeader title="Capitanas" onBack={goBack} actions={isStaffAccount ? <StaffMenu /> : undefined} />

      <main className="admin-detail">
        {loadError && (
          <div className="admin-error" role="alert">
            <p>{loadError}</p>
            <Button variant="ghost" onClick={load}>Reintentar</Button>
          </div>
        )}

        {!data && !loadError && (
          <>
            <Skeleton width="50%" height="1.25rem" />
            <Skeleton width="100%" height="4rem" />
          </>
        )}

        {data && (
          <>
            <div>
              <h2 className="admin-detail__title"><UserName name={data.name} verified={data.verified} /></h2>
              <p className="admin-detail__status">{data.slug}</p>
            </div>

            {!data.verified && (
              <p className="admin-text">Las coordinadoras solo se designan en comunidades verificadas.</p>
            )}
            {data.verified && !data.ownerRuleMet && (
              <p className="admin-captains__warning" role="note">
                La propietaria no es la cuenta de la asociación ni una coordinadora designada.
              </p>
            )}

            {data.captains.length === 0 ? (
              <EmptyNote text="No tiene capitanas." />
            ) : (
              <ul className="admin-list admin-captains">
                {data.captains.map((captain) => (
                  <CaptainRow
                    key={captain.username}
                    captain={captain}
                    verified={data.verified}
                    onDesignate={(target) => designate(target, false)}
                    onAsk={ask}
                  />
                ))}
              </ul>
            )}
            <FormError message={rowError} />

            {data.verified && (
              <form
                className="admin-captains__form"
                onSubmit={(event) => { event.preventDefault(); designate(username, true) }}
              >
                <Input
                  id="captain-username"
                  label="Designar a una miembro"
                  placeholder="@usuaria"
                  value={username}
                  autoCapitalize="none"
                  autoCorrect="off"
                  autoComplete="off"
                  maxLength={50}
                  error={formError}
                  onChange={(event) => { setUsername(event.target.value); setFormError('') }}
                />
                <Button type="submit" variant="primary" loading={designating} disabled={!username.trim()}>
                  Designar coordinadora
                </Button>
              </form>
            )}

            <section className="admin-block">
              <h3>Cambios de rol de las capitanas</h3>
              {log.error && <p className="admin-text" role="alert">{log.error}</p>}
              {!log.error && log.loading && log.items.length === 0 && <Skeleton width="80%" height="0.875rem" />}
              {!log.loading && !log.error && log.items.length === 0 && <p className="admin-text">Sin cambios.</p>}
              {log.items.length > 0 && (
                <ul className="admin-history">
                  {log.items.map((entry) => (
                    <li key={entry.id}>
                      {at(entry.actorUsername)} {LOG_LABELS[entry.action] ?? entry.action} {at(entry.targetUsername)}
                      <span className="admin-user__meta"> · {formatDay(entry.createdAt)}</span>
                    </li>
                  ))}
                </ul>
              )}
              {log.nextBefore && <LoadMore hasMore loading={log.loading} onLoadMore={() => { setLog((current) => ({ ...current, loading: true, error: '' })); loadLog(log.nextBefore) }} />}
            </section>
          </>
        )}
      </main>

      <ConfirmSheet
        open={asking?.kind === 'owner'}
        title="Hacer propietaria"
        message={asking ? `La propiedad pasa a @${asking.captain.username}${owner ? ` y @${owner.username} sigue como moderadora` : ''}. La comunidad conserva el sello.` : ''}
        confirmLabel="Hacer propietaria"
        loading={busy}
        error={askError}
        onConfirm={confirm}
        onCancel={() => { if (!busy) setAsking(null) }}
      />

      <ConfirmSheet
        open={asking?.kind === 'remove'}
        title="Retirar de capitana"
        message={asking ? `@${asking.captain.username} pasa a ser miembro.` : ''}
        confirmLabel="Retirar"
        destructive
        loading={busy}
        error={askError}
        onConfirm={confirm}
        onCancel={() => { if (!busy) setAsking(null) }}
      />
    </div>
  )
}
