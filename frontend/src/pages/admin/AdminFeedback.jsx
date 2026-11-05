import { useState } from 'react'
import { useAdminFeedback } from '../../features/admin/hooks/useAdminFeedback.js'
import { markFeedbackSeenRequest } from '../../features/admin/services/feedback.service.js'
import { formatDateTime } from '../../features/admin/utils/reportLabels.js'
import Button from '../../shared/forms/Button.jsx'
import { Chip, ChipRow } from '../../shared/ui/Chip.jsx'
import EmptyState from '../../shared/ui/EmptyState.jsx'
import Skeleton from '../../shared/ui/Skeleton.jsx'
import LoadMore from '../../shared/ui/LoadMore'

const CATEGORY_LABELS = { BUG: 'Algo no funciona', IDEA: 'Idea', OTRO: 'Otra cosa' }
const FILTERS = [
  { value: 'NEW', label: 'Nuevos' },
  { value: 'SEEN', label: 'Vistos' },
  { value: '', label: 'Todos' },
]

function FeedbackRow({ item, onSeen }) {
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')

  const markSeen = async () => {
    setBusy(true)
    setError('')
    try {
      await markFeedbackSeenRequest(item.id)
      onSeen(item.id)
    } catch {
      setError('No se ha podido marcar como visto.')
    } finally {
      setBusy(false)
    }
  }

  return (
    <li className="admin-row">
      <span className="admin-row__title">{CATEGORY_LABELS[item.category] ?? item.category}</span>
      <span className="admin-row__meta">
        {item.author ? `@${item.author}` : 'cuenta eliminada'} · {formatDateTime(item.createdAt)}
        {item.pageUrl && ` · ${item.pageUrl}`}
      </span>
      {/* Always text: React escapes it, and white-space keeps her line breaks */}
      <p className="admin-text admin-feedback__message">{item.message}</p>
      {item.userAgent && <span className="admin-row__meta admin-feedback__agent">{item.userAgent}</span>}
      {error && <p className="admin-verification__error" role="alert">{error}</p>}
      {item.status === 'NEW' ? (
        <div className="admin-verification__actions">
          <Button variant="secondary" size="small" loading={busy} onClick={markSeen}>Marcar como visto</Button>
        </div>
      ) : (
        <span className="admin-row__status">Visto</span>
      )}
    </li>
  )
}

/** Feedback list of the staff (T25d). */
export default function AdminFeedback() {
  const [status, setStatus] = useState('NEW')
  const { items, hasMore, loading, error, loadMore, retry, patch } = useAdminFeedback(status || undefined)

  return (
    <>
      <ChipRow label="Filtrar comentarios">
        {FILTERS.map(({ value, label }) => (
          <Chip key={value || 'all'} selected={status === value} onClick={() => setStatus(value)}>{label}</Chip>
        ))}
      </ChipRow>

      {error && (
        <div className="admin-error" role="alert">
          <p>{error}</p>
          <Button variant="ghost" onClick={retry}>Reintentar</Button>
        </div>
      )}

      {loading && items.length === 0 && (
        <ul className="admin-list" aria-label="Cargando comentarios">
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
          title={status === 'NEW' ? 'No hay comentarios nuevos' : 'No hay comentarios aquí'}
          description="Lo que envíen las usuarias desde Ajustes aparecerá en esta lista."
        />
      )}

      {items.length > 0 && (
        <ul className="admin-list">
          {items.map((item) => (
            <FeedbackRow key={item.id} item={item} onSeen={(id) => patch(id, { status: 'SEEN' })} />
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
