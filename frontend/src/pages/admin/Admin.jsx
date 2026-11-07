import { useState } from 'react'
import { FaPlus } from 'react-icons/fa'
import { Link, useSearchParams } from 'react-router-dom'
import { useIsAdmin } from '../../features/admin/hooks/useIsAdmin.js'
import { useAdminReports } from '../../features/admin/hooks/useAdminReports.js'
import { REASON_LABELS, STATUS_LABELS, TYPE_LABELS, formatDateTime } from '../../features/admin/utils/reportLabels.js'
import Button from '../../shared/forms/Button.jsx'
import Input from '../../shared/forms/Input.jsx'
import BottomSheet from '../../shared/ui/BottomSheet.jsx'
import { Chip, ChipRow } from '../../shared/ui/Chip.jsx'
import EmptyState from '../../shared/ui/EmptyState.jsx'
import PageHeader from '../../shared/ui/PageHeader.jsx'
import Skeleton from '../../shared/ui/Skeleton.jsx'
import Tabs from '../../shared/ui/Tabs.jsx'
import AdminFeedback from './AdminFeedback.jsx'
import AdminInvites from './AdminInvites.jsx'
import AdminVerifications from './AdminVerifications.jsx'
import './Admin.css'
import LoadMore from '../../shared/ui/LoadMore'
import useBack from '../../shared/hooks/useBack'

const STATUSES = ['OPEN', 'DISMISSED', 'ACTIONED']

function ReportQueue({ status, type }) {
  const { items, hasMore, loading, error, loadMore, retry } = useAdminReports({ status, type })

  return (
    <>
      {error && (
        <div className="admin-error" role="alert">
          <p>{error}</p>
          <Button variant="ghost" onClick={retry}>Reintentar</Button>
        </div>
      )}

      {loading && items.length === 0 && (
        <ul className="admin-list" aria-label="Cargando denuncias">
          {[0, 1, 2].map((n) => (
            <li key={n} className="admin-row admin-row--skeleton">
              <Skeleton width="40%" height="1rem" />
              <Skeleton width="70%" height="0.875rem" />
            </li>
          ))}
        </ul>
      )}

      {!loading && !error && items.length === 0 && (
        <EmptyState
          title={status === 'OPEN' ? 'No hay denuncias abiertas' : 'No hay denuncias aquí'}
          description="Cuando alguien denuncie algo, aparecerá en esta lista."
        />
      )}

      {items.length > 0 && (
        <ul className="admin-list">
          {items.map((report) => (
            <li key={report.id}>
              <Link to={`/admin/reports/${report.id}`} className="admin-row">
                <span className="admin-row__title">
                  {TYPE_LABELS[report.targetType] ?? report.targetType} · {REASON_LABELS[report.reason] ?? report.reason}
                </span>
                <span className="admin-row__meta">
                  Denuncia de @{report.reporterUsername} · {formatDateTime(report.createdAt)}
                  {report.openReportsOnTarget > 1 && ` · ${report.openReportsOnTarget} abiertas sobre lo mismo`}
                </span>
                {status !== 'OPEN' && <span className="admin-row__status">{STATUS_LABELS[report.status]}</span>}
              </Link>
            </li>
          ))}
        </ul>
      )}

      {hasMore && (
        <div className="admin-more">
          <LoadMore hasMore loading={loading} onLoadMore={loadMore} />
        </div>
      )}
    </>
  )
}

function Admin() {
  const goBack = useBack('/settings')
  const [searchParams, setSearchParams] = useSearchParams()
  const isAdmin = useIsAdmin() === 'admin'
  // Invitations are for ADMIN only: a moderator (or a link typed by hand) stays on the reports
  const requested = searchParams.get('tab')
  // Feedback (T25d) is for all the staff; the rest of the sections only for ADMIN
  const tab = requested === 'feedback' || (isAdmin && (requested === 'invites' || requested === 'verifications')) ? requested : 'reports'
  const [creatingInvite, setCreatingInvite] = useState(false)
  const [status, setStatus] = useState('OPEN')
  const [type, setType] = useState('')
  const [sheetOpen, setSheetOpen] = useState(false)
  const [draftType, setDraftType] = useState('')

  const openSheet = () => {
    setDraftType(type)
    setSheetOpen(true)
  }
  const apply = (next) => {
    setType(next)
    setSheetOpen(false)
  }

  return (
    <div className="admin-page">
      <PageHeader
        title="Moderación"
        onBack={goBack}
        actions={tab === 'invites' ? (
          <button type="button" onClick={() => setCreatingInvite(true)} aria-label="Crear invitación" title="Crear invitación">
            <FaPlus aria-hidden="true" />
          </button>
        ) : null}
      />

      <Tabs
        label="Secciones de moderación"
        idPrefix="admin"
        value={tab}
        onChange={(id) => setSearchParams(id === 'reports' ? {} : { tab: id }, { replace: true })}
        tabs={[
          { id: 'reports', label: 'Denuncias' },
          { id: 'feedback', label: 'Feedback' },
          ...(isAdmin ? [{ id: 'verifications', label: 'Verificaciones' }, { id: 'invites', label: 'Invitaciones' }] : []),
        ]}
      />

      {tab === 'feedback' ? (
        <AdminFeedback />
      ) : tab === 'invites' ? (
        <AdminInvites creating={creatingInvite} onCloseCreator={() => setCreatingInvite(false)} />
      ) : tab === 'verifications' ? (
        <AdminVerifications />
      ) : (
        <>
      <ChipRow label="Filtrar denuncias">
        {STATUSES.map((value) => (
          <Chip key={value} selected={status === value} onClick={() => setStatus(value)}>
            {value === 'OPEN' ? 'Abiertas' : value === 'DISMISSED' ? 'Descartadas' : 'Resueltas'}
          </Chip>
        ))}
        <Chip selected={Boolean(type)} onClick={openSheet}>{type ? 'Filtros · 1' : 'Filtros'}</Chip>
      </ChipRow>

      <ReportQueue key={`${status}|${type}`} status={status} type={type || undefined} />
        </>
      )}

      <BottomSheet
        open={sheetOpen}
        title="Filtros"
        onClose={() => setSheetOpen(false)}
        footer={(
          <>
            <Button variant="primary" onClick={() => apply(draftType)}>Aplicar</Button>
            <Button variant="ghost" onClick={() => apply('')}>Quitar filtros</Button>
          </>
        )}
      >
        <Input as="select" id="admin-type-filter" label="Tipo de contenido" value={draftType} onChange={(event) => setDraftType(event.target.value)}>
          <option value="">Todos</option>
          {Object.entries(TYPE_LABELS).map(([value, label]) => (
            <option key={value} value={value}>{label}</option>
          ))}
        </Input>
      </BottomSheet>
    </div>
  )
}

export default Admin
