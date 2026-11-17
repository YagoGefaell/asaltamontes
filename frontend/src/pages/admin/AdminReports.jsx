import { useState } from 'react'
import { Link } from 'react-router-dom'
import { useAdminReports } from '../../features/admin/hooks/useAdminReports.js'
import { REASON_LABELS, STATUS_LABELS, TYPE_LABELS, formatDateTime } from '../../features/admin/utils/reportLabels.js'
import Button from '../../shared/forms/Button.jsx'
import Input from '../../shared/forms/Input.jsx'
import EmptyState from '../../shared/ui/EmptyState.jsx'
import PageHeader from '../../shared/ui/PageHeader.jsx'
import Skeleton from '../../shared/ui/Skeleton.jsx'
import './Admin.css'
import LoadMore from '../../shared/ui/LoadMore'
import { useAuth } from '../../features/auth/hooks/useAuth.js'
import useBack from '../../shared/hooks/useBack'
import Tabs from '../../shared/ui/Tabs.jsx'

const STATUS_TABS = [
  { id: 'OPEN', label: 'Abiertas' },
  { id: 'DISMISSED', label: 'Descartadas' },
  { id: 'ACTIONED', label: 'Resueltas' },
]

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

function AdminReports() {
  const goBack = useBack('/settings')
  // The administration account (T45b) already has its header and section tabs (StaffLayout)
  const { isStaffAccount } = useAuth()
  const [status, setStatus] = useState('OPEN')
  const [type, setType] = useState('')
  return (
    <div className="admin-page">
      {!isStaffAccount && <PageHeader title="Denuncias" onBack={goBack} />}

      <Tabs tabs={STATUS_TABS} value={status} onChange={setStatus} label="Filtrar denuncias" idPrefix="reports-tab" />
      <div className="admin-filter">
        <Input as="select" id="admin-type-filter" label="Tipo de contenido" value={type} onChange={(event) => setType(event.target.value)}>
          <option value="">Todos</option>
          {Object.entries(TYPE_LABELS).map(([value, label]) => (
            <option key={value} value={value}>{label}</option>
          ))}
        </Input>
      </div>

      <ReportQueue key={`${status}|${type}`} status={status} type={type || undefined} />
    </div>
  )
}

export default AdminReports
