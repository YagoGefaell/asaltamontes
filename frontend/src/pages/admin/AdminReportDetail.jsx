import { useEffect, useState } from 'react'
import { useParams } from 'react-router-dom'
import {
  dismissReportRequest,
  getAdminReportRequest,
  removeReportedContentRequest,
  suspendReportedUserRequest,
} from '../../features/admin/services/admin.service.js'
import {
  REASON_LABELS,
  REMOVE_EFFECT,
  STATUS_LABELS,
  TYPE_LABELS,
  formatDateTime,
} from '../../features/admin/utils/reportLabels.js'
import Button from '../../shared/forms/Button.jsx'
import Input from '../../shared/forms/Input.jsx'
import { Chip } from '../../shared/ui/Chip.jsx'
import ConfirmSheet from '../../shared/ui/ConfirmSheet.jsx'
import PageHeader from '../../shared/ui/PageHeader.jsx'
import Skeleton from '../../shared/ui/Skeleton.jsx'
import './Admin.css'
import { useAuth } from '../../features/auth/hooks/useAuth.js'
import StaffMenu from '../../features/admin/components/StaffMenu.jsx'
import useBack from '../../shared/hooks/useBack'

const NOTE_MAX = 1000
const MAX_DAYS = 3650
const DAY_SHORTCUTS = [1, 7, 30]
const SHEET_TITLES = { remove: 'Borrar contenido', suspend: 'Suspender cuenta', dismiss: 'Descartar denuncia' }

// details, contentSnapshot and the note are user-written free text: always rendered as React text nodes
// (escaped, with line breaks kept by CSS), never as HTML.
function Field({ label, children }) {
  return (
    <div className="admin-field">
      <dt>{label}</dt>
      <dd>{children}</dd>
    </div>
  )
}

function AdminReportDetail() {
  const { id } = useParams()
  const goBack = useBack('/admin/reports')
  const { isStaffAccount } = useAuth()
  const [report, setReport] = useState(null)
  const [loadError, setLoadError] = useState('')
  const [sheet, setSheet] = useState(null) // 'dismiss' | 'remove' | 'suspend' | null
  const [note, setNote] = useState('')
  const [busy, setBusy] = useState(false)
  const [actionError, setActionError] = useState('')
  const [days, setDays] = useState('7')
  const [permanent, setPermanent] = useState(false)

  useEffect(() => {
    let active = true
    getAdminReportRequest(id)
      .then((data) => active && setReport(data))
      .catch((err) => {
        if (active) setLoadError(err.status === 404 ? 'Esta denuncia ya no existe.' : 'No se ha podido cargar la denuncia.')
      })
    return () => {
      active = false
    }
  }, [id])

  const openSheet = (which) => {
    setNote('')
    setActionError('')
    setDays('7')
    setPermanent(false)
    setSheet(which)
  }

  const daysNumber = Number(days)
  const daysValid = Number.isInteger(daysNumber) && daysNumber >= 1 && daysNumber <= MAX_DAYS

  const run = async () => {
    if (sheet === 'suspend' && !permanent && !daysValid) {
      setActionError(`Indica un número de días entre 1 y ${MAX_DAYS}.`)
      return
    }
    setBusy(true)
    setActionError('')
    try {
      if (sheet === 'suspend') {
        setReport(await suspendReportedUserRequest(id, { days: daysNumber, permanent }, note.trim()))
      } else {
        const request = sheet === 'dismiss' ? dismissReportRequest : removeReportedContentRequest
        setReport(await request(id, note.trim()))
      }
      setSheet(null)
    } catch (err) {
      setActionError(err.status === 403
        ? (sheet === 'suspend' ? 'No puedes suspender a esta cuenta.' : 'No tienes permiso para hacer esto.')
        : err.status === 409 && sheet === 'suspend' ? 'Esta cuenta ya está suspendida.'
          : err.message || 'No se ha podido completar la acción.')
    } finally {
      setBusy(false)
    }
  }

  const isOpen = report?.status === 'OPEN'
  const canSuspend = isOpen && Boolean(report.reportedUsername)
  const canRemove = isOpen && report.targetType !== 'USER' && report.contentAvailable !== false

  return (
    <div className="admin-page">
      <PageHeader title="Denuncia" onBack={goBack} actions={isStaffAccount ? <StaffMenu /> : undefined} />

      <main className="admin-detail">
        {loadError && <p className="admin-error" role="alert">{loadError}</p>}

        {!report && !loadError && (
          <>
            <Skeleton width="50%" height="1.25rem" />
            <Skeleton width="100%" height="4rem" />
          </>
        )}

        {report && (
          <>
            <h2 className="admin-detail__title">
              {TYPE_LABELS[report.targetType] ?? report.targetType} · {REASON_LABELS[report.reason] ?? report.reason}
            </h2>
            <p className="admin-detail__status">{STATUS_LABELS[report.status] ?? report.status}</p>

            <dl className="admin-fields">
              <Field label="Denunciada por">@{report.reporterUsername}</Field>
              {report.reportedUsername && <Field label="Autora o cuenta denunciada">@{report.reportedUsername}</Field>}
              {report.targetType === 'USER' && <Field label="Cuenta">@{report.target}</Field>}
              {report.targetType === 'COMMUNITY' && <Field label="Comunidad">{report.target}</Field>}
              <Field label="Fecha">{formatDateTime(report.createdAt)}</Field>
              <Field label="Denuncias abiertas sobre lo mismo">{report.openReportsOnTarget}</Field>
              {report.contentAvailable === false && <Field label="Estado del contenido">Ya no existe</Field>}
            </dl>

            {report.details && (
              <section className="admin-block">
                <h3>Detalles de la denunciante</h3>
                <p className="admin-text">{report.details}</p>
              </section>
            )}

            {report.contentSnapshot && (
              <section className="admin-block">
                <h3>Copia del contenido</h3>
                <p className="admin-text">{report.contentSnapshot}</p>
              </section>
            )}

            {!isOpen && (
              <section className="admin-block">
                <h3>Resolución</h3>
                <p className="admin-text">
                  {STATUS_LABELS[report.status]} por @{report.handledByUsername} · {formatDateTime(report.handledAt)}
                  {report.resolution ? `\n${report.resolution}` : ''}
                </p>
              </section>
            )}

            {isOpen && (
              <div className="admin-actions">
                {canRemove && (
                  <Button variant="danger" onClick={() => openSheet('remove')}>Borrar contenido</Button>
                )}
                {canSuspend && (
                  <Button variant="secondary" onClick={() => openSheet('suspend')}>Suspender cuenta</Button>
                )}
                <Button variant="ghost" onClick={() => openSheet('dismiss')}>Descartar denuncia</Button>
              </div>
            )}
          </>
        )}
      </main>

      <ConfirmSheet
        open={sheet !== null}
        title={SHEET_TITLES[sheet] ?? 'Descartar denuncia'}
        message={sheet === 'remove'
          ? `${REMOVE_EFFECT[report?.targetType] ?? ''} Se cerrarán todas las denuncias abiertas sobre ello. No se puede deshacer.`
          : sheet === 'suspend'
            ? `@${report?.reportedUsername} no podrá iniciar sesión y se cerrarán sus sesiones. Esta denuncia se cierra como resuelta.`
            : 'Solo se cierra esta denuncia. La misma usuaria no podrá volver a denunciar lo mismo durante 7 días.'}
        confirmLabel={sheet === 'remove' ? 'Borrar contenido' : sheet === 'suspend' ? 'Suspender' : 'Descartar'}
        destructive={sheet !== 'dismiss'}
        loading={busy}
        error={actionError}
        onConfirm={run}
        onCancel={() => setSheet(null)}
      >
        {sheet === 'suspend' && (
          <>
            <div className="admin-duration" role="group" aria-label="Duración de la suspensión">
              {DAY_SHORTCUTS.map((value) => (
                <Chip
                  key={value}
                  selected={!permanent && days === String(value)}
                  onClick={() => { setActionError(''); setPermanent(false); setDays(String(value)) }}
                >
                  {value === 1 ? '1 día' : `${value} días`}
                </Chip>
              ))}
              <Chip selected={permanent} onClick={() => { setActionError(''); setPermanent(true) }}>Permanente</Chip>
            </div>
            {!permanent && (
              <Input
                id="admin-suspend-days"
                label="Días"
                type="number"
                inputMode="numeric"
                min={1}
                max={MAX_DAYS}
                value={days}
                onChange={(event) => setDays(event.target.value)}
              />
            )}
          </>
        )}
        <Input
          as="textarea"
          id="admin-resolution-note"
          label="Nota (opcional)"
          rows={3}
          maxLength={NOTE_MAX}
          value={note}
          onChange={(event) => setNote(event.target.value)}
        />
      </ConfirmSheet>
    </div>
  )
}

export default AdminReportDetail
