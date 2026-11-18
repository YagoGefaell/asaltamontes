import { useState } from 'react'
import { Link } from 'react-router-dom'
import { useAdminUsers, useDebounced } from '../../features/admin/hooks/useAdminData.js'
import {
  USER_ROLE_LABELS,
  USER_STATUS_FILTERS,
  USER_STATUS_LABELS,
  formatCount,
  formatDay,
  formatLastActive,
} from '../../features/admin/utils/adminLabels.js'
import Button from '../../shared/forms/Button.jsx'
import Avatar from '../../shared/ui/Avatar.jsx'
import { Chip, ChipRow } from '../../shared/ui/Chip.jsx'
import EmptyState from '../../shared/ui/EmptyState.jsx'
import LoadMore from '../../shared/ui/LoadMore.jsx'
import SearchField from '../../shared/ui/SearchField.jsx'
import Skeleton from '../../shared/ui/Skeleton.jsx'
import AdminScreen from './AdminScreen.jsx'
import './Admin.css'

function UserRow({ user }) {
  const name = user.fullName || user.username
  const flags = [
    user.role !== 'USER' ? USER_ROLE_LABELS[user.role] ?? user.role : null,
    user.status !== 'ACTIVE' ? USER_STATUS_LABELS[user.status] ?? user.status : null,
  ].filter(Boolean)
  return (
    <li>
      <Link to={`/admin/users/${encodeURIComponent(user.username)}`} className="admin-user">
        <Avatar src={user.avatarUrl} name={name} size="md" />
        <span className="admin-user__body">
          <span className="admin-user__name">{name}</span>
          <span className="admin-user__meta">
            @{user.username}
            {flags.length > 0 && <strong className="admin-user__flag"> · {flags.join(' · ')}</strong>}
          </span>
          <span className="admin-user__meta">
            Alta {formatDay(user.createdAt)} · {user.lastActiveOn ? `Activa ${formatLastActive(user.lastActiveOn)}` : 'Sin actividad registrada'}
          </span>
          <span className="admin-user__meta">
            {formatCount(user.communities)} {user.communities === 1 ? 'comunidad' : 'comunidades'} ·{' '}
            {formatCount(user.eventsOrganized)} {user.eventsOrganized === 1 ? 'quedada organizada' : 'quedadas organizadas'}
          </span>
        </span>
      </Link>
    </li>
  )
}

function UsersSkeleton() {
  return (
    <ul className="admin-list" aria-label="Cargando usuarias">
      {[0, 1, 2, 3].map((n) => (
        <li key={n} className="admin-user admin-user--skeleton">
          <Skeleton width="44px" height="44px" circle />
          <span className="admin-user__body">
            <Skeleton width="40%" height="1rem" />
            <Skeleton width="70%" height="0.875rem" />
          </span>
        </li>
      ))}
    </ul>
  )
}

/** «Usuarias»: search, status filter and the list with infinite scroll (T46c, pattern of T39). No email here. */
export default function AdminUsers() {
  const [text, setText] = useState('')
  const [status, setStatus] = useState('')
  const q = useDebounced(text.trim())
  const { data, isPending, error, hasNextPage, isFetchingNextPage, fetchNextPage, refetch } = useAdminUsers({ q, status })
  const items = data?.pages.flatMap((page) => page.items) ?? []
  const denied = error?.status === 403
  const searching = Boolean(q) || Boolean(status)

  return (
    <AdminScreen title="Usuarias">
      <div className="admin-search">
        <SearchField
          label="Buscar usuarias"
          placeholder="Buscar por nombre o @usuaria"
          value={text}
          onChange={setText}
          onClear={() => setText('')}
          maxLength={50}
        />
      </div>
      <ChipRow label="Filtrar por estado">
        {USER_STATUS_FILTERS.map((filter) => (
          <Chip key={filter.id} selected={status === filter.id} onClick={() => setStatus(filter.id)}>
            {filter.label}
          </Chip>
        ))}
      </ChipRow>

      {error && items.length === 0 && (
        <div className="admin-error" role="alert">
          <p>{denied ? 'No tienes acceso a esta sección.' : 'No se han podido cargar las usuarias.'}</p>
          {!denied && <Button variant="ghost" onClick={() => refetch()}>Reintentar</Button>}
        </div>
      )}
      {isPending && !error && <UsersSkeleton />}
      {!isPending && !error && items.length === 0 && (
        <EmptyState
          title={searching ? 'No hay usuarias con ese filtro' : 'Todavía no hay usuarias'}
          description={searching ? 'Prueba con otro nombre o con otro estado.' : undefined}
        />
      )}
      {items.length > 0 && (
        <ul className="admin-list">
          {items.map((user) => <UserRow key={user.username} user={user} />)}
        </ul>
      )}
      {items.length > 0 && error && (
        <p className="admin-verification__error admin-more" role="alert">No se han podido cargar más usuarias.</p>
      )}
      {hasNextPage && (
        <div className="admin-more">
          <LoadMore hasMore loading={isFetchingNextPage} onLoadMore={() => fetchNextPage()} />
        </div>
      )}
    </AdminScreen>
  )
}
