import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { FaSyncAlt } from 'react-icons/fa'
import { useAdminStats } from '../../features/admin/hooks/useAdminData.js'
import { formatAgo, formatBytes, formatCount, formatDay } from '../../features/admin/utils/adminLabels.js'
import Button from '../../shared/forms/Button.jsx'
import Skeleton from '../../shared/ui/Skeleton.jsx'
import AdminScreen from './AdminScreen.jsx'
import './Admin.css'

/** Re-renders every 30 s so «hace N min» keeps counting without asking the server again. */
function useNow() {
  const [now, setNow] = useState(() => Date.now())
  useEffect(() => {
    const timer = setInterval(() => setNow(Date.now()), 30 * 1000)
    return () => clearInterval(timer)
  }, [])
  return now
}

function Tile({ value, label, hint, to }) {
  const body = (
    <>
      <span className="admin-tile__value">{value}</span>
      <span className="admin-tile__label">{label}</span>
      {hint && <span className="admin-tile__hint">{hint}</span>}
    </>
  )
  return to
    ? <Link to={to} className="admin-tile admin-tile--link">{body}</Link>
    : <div className="admin-tile">{body}</div>
}

function Group({ title, children }) {
  return (
    <section className="admin-group" aria-label={title}>
      <h2 className="admin-group__title">{title}</h2>
      <div className="admin-tiles">{children}</div>
    </section>
  )
}

function StatsSkeleton() {
  return (
    <div className="admin-status" aria-label="Cargando cifras">
      {[0, 1, 2].map((n) => (
        <section key={n} className="admin-group">
          <Skeleton width="30%" height="0.875rem" />
          <div className="admin-tiles">
            <div className="admin-tile"><Skeleton width="50%" height="1.5rem" /><Skeleton width="80%" height="0.875rem" /></div>
            <div className="admin-tile"><Skeleton width="50%" height="1.5rem" /><Skeleton width="80%" height="0.875rem" /></div>
          </div>
        </section>
      ))}
    </div>
  )
}

function Stats({ data }) {
  const { now, users, activity, chat, events, communities, moderation, service } = data
  const disk = typeof service?.diskFreeBytes === 'number' && typeof service?.diskTotalBytes === 'number'
    ? `${formatBytes(service.diskFreeBytes)} de ${formatBytes(service.diskTotalBytes)}`
    : '-'
  return (
    <div className="admin-status">
      <Group title="Ahora">
        <Tile
          value={formatCount(now?.connectedUsers)}
          label="Conectadas ahora"
          hint="Usuarias con la app abierta en este momento (no cuenta las que la tienen solo instalada)."
        />
      </Group>
      <Group title="Usuarias">
        <Tile value={formatCount(users?.total)} label="En total" />
        <Tile value={formatCount(users?.new7Days)} label="Nuevas en 7 días" />
        <Tile value={formatCount(users?.new30Days)} label="Nuevas en 30 días" />
        <Tile value={formatCount(users?.suspended)} label="Suspendidas" />
      </Group>
      <Group title="Actividad">
        <Tile value={formatCount(activity?.today)} label="Activas hoy" />
        <Tile value={formatCount(activity?.last7Days)} label="Activas en 7 días" />
        <Tile value={formatCount(activity?.last30Days)} label="Activas en 30 días" />
      </Group>
      <Group title="Chat">
        <Tile value={formatCount(chat?.messagesToday)} label="Mensajes hoy" />
        <Tile value={formatCount(chat?.messages7Days)} label="Mensajes en 7 días" />
      </Group>
      <Group title="Quedadas">
        <Tile value={formatCount(events?.upcoming)} label="Próximas" />
        <Tile value={formatCount(events?.created7Days)} label="Creadas en 7 días" />
        <Tile value={formatCount(events?.seatsTaken)} label="Plazas ocupadas" />
      </Group>
      <Group title="Comunidades">
        <Tile value={formatCount(communities?.total)} label="En total" />
        <Tile value={formatCount(communities?.new30Days)} label="Nuevas en 30 días" />
      </Group>
      <Group title="Moderación">
        <Tile value={formatCount(moderation?.pendingReports)} label="Denuncias pendientes" to="/admin/reports" />
        <Tile value={formatCount(moderation?.unseenFeedback)} label="Feedback sin ver" to="/admin/feedback" />
        <Tile value={formatCount(moderation?.pendingVerifications)} label="Verificaciones pendientes" to="/admin/verifications" />
      </Group>
      <Group title="Servicio">
        <Tile value={service?.version || '-'} label="Versión" />
        <Tile value={service?.startedAt ? formatDay(service.startedAt) : '-'} label="Arrancado desde" />
        <Tile value={disk} label="Disco libre" />
        <Tile value={formatCount(service?.webPushDevices)} label="Notificaciones activadas" />
      </Group>
    </div>
  )
}

/** «Estado»: figures of the service for ADMIN (T46c). Tiles only, no charts. */
export default function AdminStatus() {
  const { data, isPending, error, refetch } = useAdminStats()
  const now = useNow()
  // Only her own tap shows the button as busy (the 30 s background refresh must not make it flicker)
  const [refreshing, setRefreshing] = useState(false)
  const refresh = async () => {
    setRefreshing(true)
    try {
      await refetch()
    } finally {
      setRefreshing(false)
    }
  }
  const denied = error?.status === 403

  return (
    <AdminScreen title="Estado">
      <div className="admin-status-bar">
        <p className="admin-status-bar__updated" aria-live="polite">
          {data?.generatedAt ? `Actualizado ${formatAgo(data.generatedAt, now)}` : ''}
        </p>
        <Button variant="ghost" size="small" onClick={refresh} loading={refreshing}>
          <FaSyncAlt aria-hidden="true" /> Refrescar
        </Button>
      </div>

      {error && !data && (
        <div className="admin-error" role="alert">
          <p>{denied ? 'No tienes acceso a esta sección.' : 'No se han podido cargar las cifras.'}</p>
          {!denied && <Button variant="ghost" onClick={() => refetch()}>Reintentar</Button>}
        </div>
      )}
      {isPending && !error && <StatsSkeleton />}
      {data && <Stats data={data} />}
    </AdminScreen>
  )
}
