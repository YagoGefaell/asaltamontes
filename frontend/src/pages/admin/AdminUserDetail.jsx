import { useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { useQueryClient } from '@tanstack/react-query'
import { useAdminUser } from '../../features/admin/hooks/useAdminData.js'
import { suspendUserRequest, unsuspendUserRequest, unverifyUserRequest, verifyUserRequest } from '../../features/admin/services/admin.service.js'
import {
  SIGN_IN_LABELS,
  SUSPENSION_ACTION_LABELS,
  USER_ROLE_LABELS,
  USER_STATUS_LABELS,
  formatCount,
  formatDay,
  formatLastActive,
  formatSuspensionNote,
} from '../../features/admin/utils/adminLabels.js'
import StaffMenu from '../../features/admin/components/StaffMenu.jsx'
import SuspensionFields from '../../features/admin/components/SuspensionFields.jsx'
import { MAX_SUSPENSION_DAYS, validSuspensionDays } from '../../features/admin/utils/suspension.js'
import { useAuth } from '../../features/auth/hooks/useAuth.js'
import { invalidate } from '../../lib/query/invalidations.js'
import { queryKeys } from '../../lib/query/queryKeys.js'
import Button from '../../shared/forms/Button.jsx'
import Input from '../../shared/forms/Input.jsx'
import useBack from '../../shared/hooks/useBack'
import Avatar from '../../shared/ui/Avatar.jsx'
import ConfirmSheet from '../../shared/ui/ConfirmSheet.jsx'
import PageHeader from '../../shared/ui/PageHeader.jsx'
import Skeleton from '../../shared/ui/Skeleton.jsx'
import { UserName } from '../../shared/ui/VerifiedBadge.jsx'
import './Admin.css'
import './AdminTiles.css'

function Field({ label, children }) {
  return (
    <div className="admin-field">
      <dt>{label}</dt>
      <dd>{children}</dd>
    </div>
  )
}

/**
 * One user for the administration (T46c). The email is only here, never in the list. Suspending is also possible from
 * here, without a report (D-044); both suspending and reactivating ask first. T77: the ✓ of a verified account is
 * given and taken only here, also after confirming.
 */
export default function AdminUserDetail() {
  const { username } = useParams()
  const goBack = useBack('/admin/users')
  const { isStaffAccount, currentUser } = useAuth()
  const queryClient = useQueryClient()
  const { data: user, isPending, error } = useAdminUser(username)
  const [confirming, setConfirming] = useState(null) // 'suspend' | 'reactivate' | 'verify' | 'unverify' | null
  const [days, setDays] = useState('7')
  const [permanent, setPermanent] = useState(false)
  const [note, setNote] = useState('')
  const [busy, setBusy] = useState(false)
  const [actionError, setActionError] = useState('')

  const loadError = !error ? '' : error.status === 404
    ? 'Esta usuaria no existe.'
    : error.status === 403 ? 'No tienes acceso a esta sección.' : 'No se ha podido cargar la usuaria.'

  const reactivate = async () => {
    setBusy(true)
    setActionError('')
    try {
      await unsuspendUserRequest(user.username)
      queryClient.setQueryData(queryKeys.adminUser(user.username), { ...user, status: 'ACTIVE' })
      await invalidate(queryClient, 'adminUnsuspend')
      setConfirming(null)
    } catch (err) {
      setActionError(
        err.status === 409 ? 'Esta cuenta ya no está suspendida.'
          : err.status === 403 ? 'No tienes permiso para hacer esto.'
            : 'No se ha podido reactivar la cuenta. Inténtalo de nuevo.',
      )
    } finally {
      setBusy(false)
    }
  }

  const toggleVerified = async () => {
    const verify = confirming === 'verify'
    setBusy(true)
    setActionError('')
    try {
      await (verify ? verifyUserRequest(user.username) : unverifyUserRequest(user.username))
      queryClient.setQueryData(queryKeys.adminUser(user.username), { ...user, verified: verify })
      setConfirming(null)
    } catch (err) {
      setActionError(
        err.status === 409 ? (verify ? 'Esta cuenta ya está verificada.' : 'Esta cuenta ya no está verificada.')
          : err.status === 403 ? 'No tienes permiso para hacer esto.'
            : 'No se ha podido guardar. Inténtalo de nuevo.',
      )
    } finally {
      setBusy(false)
    }
  }

  const openSuspend = () => {
    setActionError('')
    setDays('7')
    setPermanent(false)
    setNote('')
    setConfirming('suspend')
  }

  const suspend = async () => {
    if (!permanent && !validSuspensionDays(days)) {
      setActionError(`Indica un número de días entre 1 y ${MAX_SUSPENSION_DAYS}.`)
      return
    }
    setBusy(true)
    setActionError('')
    try {
      const text = note.trim()
      await suspendUserRequest(user.username, { days: Number(days), permanent }, text)
      // Set in place, history entry included, so the detail is not read (and audited) again
      const entry = { action: 'USER_SUSPENDED', at: new Date().toISOString(), note: (permanent ? 'permanent' : `${Number(days)} days`) + (text ? `: ${text}` : '') }
      queryClient.setQueryData(queryKeys.adminUser(user.username), {
        ...user,
        status: 'SUSPENDED',
        suspensions: [entry, ...(user.suspensions ?? [])],
      })
      await invalidate(queryClient, 'adminUnsuspend')
      setConfirming(null)
    } catch (err) {
      setActionError(
        err.status === 409 ? 'Esta cuenta ya está suspendida.'
          : err.status === 403 ? 'No puedes suspender a esta cuenta.'
            : err.message || 'No se ha podido suspender la cuenta. Inténtalo de nuevo.',
      )
    } finally {
      setBusy(false)
    }
  }

  // Never herself or an administrator (the backend refuses too)
  const canSuspend = user?.status === 'ACTIVE' && user.role !== 'ADMIN' && user.username !== currentUser?.username

  return (
    <div className="admin-page">
      <PageHeader title="Usuaria" onBack={goBack} actions={isStaffAccount ? <StaffMenu /> : undefined} />

      <main className="admin-detail">
        {loadError && <p className="admin-error" role="alert">{loadError}</p>}

        {isPending && !error && (
          <>
            <Skeleton width="50%" height="1.25rem" />
            <Skeleton width="100%" height="6rem" />
          </>
        )}

        {user && (
          <>
            <div className="admin-user admin-user--head">
              <Avatar src={user.avatarUrl} name={user.fullName || user.username} size="lg" />
              <span className="admin-user__body">
                <h2 className="admin-detail__title"><UserName name={user.fullName || user.username} verified={user.verified} /></h2>
                <span className="admin-user__meta">
                  @{user.username} · {USER_STATUS_LABELS[user.status] ?? user.status}
                  {user.role !== 'USER' && ` · ${USER_ROLE_LABELS[user.role] ?? user.role}`}
                </span>
              </span>
            </div>

            <dl className="admin-fields admin-block">
              <Field label="Email">{user.email}</Field>
              <Field label="Email verificado">{user.emailVerified ? 'Sí' : 'No'}</Field>
              <Field label="Cuenta verificada">{user.verified ? 'Sí' : 'No'}</Field>
              <Field label="Acceso con">{SIGN_IN_LABELS[user.signInMethod] ?? user.signInMethod}</Field>
              <Field label="Alta">{formatDay(user.createdAt)}</Field>
              <Field label="Última actividad">{formatLastActive(user.lastActiveOn)}</Field>
              <Field label="Seguidoras">{formatCount(user.followers)}</Field>
              <Field label="Siguiendo">{formatCount(user.following)}</Field>
              <Field label="Comunidades">{formatCount(user.communities)}</Field>
              <Field label="Quedadas organizadas">{formatCount(user.eventsOrganized)}</Field>
              <Field label="Denuncias recibidas">
                {formatCount(user.reports?.total)}
                {user.reports?.open > 0 && (
                  <> · <Link to="/admin/reports" className="admin-link">{formatCount(user.reports.open)} abiertas</Link></>
                )}
              </Field>
            </dl>

            <section className="admin-block">
              <h3>Suspensiones</h3>
              {(user.suspensions ?? []).length === 0 ? (
                <p className="admin-text">Sin suspensiones.</p>
              ) : (
                <ul className="admin-history">
                  {user.suspensions.map((entry, index) => (
                    <li key={`${entry.at}-${index}`}>
                      <strong>{SUSPENSION_ACTION_LABELS[entry.action] ?? entry.action}</strong> · {formatDay(entry.at)}
                      {entry.note && <span className="admin-text"> {formatSuspensionNote(entry.note)}</span>}
                    </li>
                  ))}
                </ul>
              )}
            </section>

            {/* Pending deletion: no new seal (the backend refuses too), but one she has can be taken away */}
            {(user.verified || user.status !== 'PENDING_DELETION') && (
              <div className="admin-actions">
                <Button variant="secondary" onClick={() => { setActionError(''); setConfirming(user.verified ? 'unverify' : 'verify') }}>
                  {user.verified ? 'Quitar verificación' : 'Verificar cuenta'}
                </Button>
              </div>
            )}
            {user.status === 'SUSPENDED' && (
              <div className="admin-actions">
                <Button variant="secondary" onClick={() => { setActionError(''); setConfirming('reactivate') }}>Reactivar cuenta</Button>
              </div>
            )}
            {canSuspend && (
              <div className="admin-actions">
                <Button variant="danger" onClick={openSuspend}>Suspender cuenta</Button>
              </div>
            )}
          </>
        )}
      </main>

      <ConfirmSheet
        open={confirming === 'verify'}
        title="Verificar cuenta"
        message={`@${user?.username} llevará el ✓ junto a su nombre.`}
        confirmLabel="Verificar"
        loading={busy}
        error={actionError}
        onConfirm={toggleVerified}
        onCancel={() => setConfirming(null)}
      />

      <ConfirmSheet
        open={confirming === 'unverify'}
        title="Quitar verificación"
        message={`@${user?.username} dejará de llevar el ✓.`}
        confirmLabel="Quitar"
        destructive
        loading={busy}
        error={actionError}
        onConfirm={toggleVerified}
        onCancel={() => setConfirming(null)}
      />

      <ConfirmSheet
        open={confirming === 'reactivate'}
        title="Reactivar cuenta"
        message={`@${user?.username} podrá volver a iniciar sesión.`}
        confirmLabel="Reactivar"
        loading={busy}
        error={actionError}
        onConfirm={reactivate}
        onCancel={() => setConfirming(null)}
      />

      <ConfirmSheet
        open={confirming === 'suspend'}
        title="Suspender cuenta"
        message={`@${user?.username} no podrá iniciar sesión y se cerrarán sus sesiones. Quedará en el registro de moderación.`}
        confirmLabel="Suspender"
        destructive
        loading={busy}
        error={actionError}
        onConfirm={suspend}
        onCancel={() => setConfirming(null)}
      >
        <SuspensionFields
          days={days}
          permanent={permanent}
          idPrefix="admin-user-suspend"
          onDaysChange={(value) => { setActionError(''); setDays(value) }}
          onPermanentChange={(value) => { setActionError(''); setPermanent(value) }}
        />
        <Input
          as="textarea"
          id="admin-user-suspend-note"
          label="Nota (opcional)"
          rows={3}
          maxLength={1000}
          value={note}
          onChange={(event) => setNote(event.target.value)}
        />
      </ConfirmSheet>
    </div>
  )
}
