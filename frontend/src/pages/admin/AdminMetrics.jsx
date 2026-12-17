import { useEffect, useState } from 'react'
import { FaSyncAlt } from 'react-icons/fa'
import { useAdminMetrics } from '../../features/admin/hooks/useAdminData.js'
import { formatAgo, formatCount } from '../../features/admin/utils/adminLabels.js'
import Button from '../../shared/forms/Button.jsx'
import { Chip, ChipRow } from '../../shared/ui/Chip.jsx'
import Skeleton from '../../shared/ui/Skeleton.jsx'
import AdminScreen from './AdminScreen.jsx'
import './Admin.css'
import './AdminMetrics.css'

/** «2026-12-14» (a date without time) as a local date, so the day does not move with the zone of the browser. */
function localDate(day) {
  const [year, month, date] = day.split('-').map(Number)
  return new Date(year, month - 1, date)
}

export function weekLabel(monday, isCurrent) {
  if (isCurrent) return 'Esta semana'
  return localDate(monday).toLocaleDateString('es-ES', { day: 'numeric', month: 'short' })
}

export function monthLabel(yearMonth) {
  const [year, month] = yearMonth.split('-').map(Number)
  return new Date(year, month - 1, 1).toLocaleDateString('es-ES', { month: 'long' })
}

/** «Actualizado hace N min» keeps counting without asking the server again. */
function useNow() {
  const [now, setNow] = useState(() => Date.now())
  useEffect(() => {
    const timer = setInterval(() => setNow(Date.now()), 30 * 1000)
    return () => clearInterval(timer)
  }, [])
  return now
}

function Section({ title, note, children }) {
  return (
    <section className="admin-group" aria-label={title}>
      <h2 className="admin-group__title">{title}</h2>
      {note && <p className="admin-metrics__note">{note}</p>}
      {children}
    </section>
  )
}

/** One row per week, the newest first; `columns` are { label, values } with one value per week. */
function WeekTable({ weeks, columns, caption }) {
  const rows = weeks.map((monday, index) => ({ monday, index })).reverse()
  return (
    <div className="admin-metrics__table-wrap">
      <table className="admin-metrics__table" aria-label={caption}>
        <thead>
          <tr>
            <th scope="col">Semana</th>
            {columns.map((column) => <th key={column.label} scope="col">{column.label}</th>)}
          </tr>
        </thead>
        <tbody>
          {rows.map(({ monday, index }) => (
            <tr key={monday}>
              <th scope="row">{weekLabel(monday, index === weeks.length - 1)}</th>
              {columns.map((column) => <td key={column.label}>{formatCount(column.values?.[index])}</td>)}
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  )
}

function MetricsSkeleton() {
  return (
    <div className="admin-status" aria-label="Cargando métricas">
      {[0, 1].map((n) => (
        <section key={n} className="admin-group">
          <Skeleton width="30%" height="0.875rem" />
          <div className="admin-metrics__skeleton-rows">
            {[0, 1, 2, 3].map((row) => <Skeleton key={row} width="100%" height="1.25rem" />)}
          </div>
        </section>
      ))}
    </div>
  )
}

const cityName = (zone) => zone.name ?? 'Sin ciudad'

function Metrics({ data }) {
  // -1 = every city
  const [selected, setSelected] = useState(-1)
  const { weeks, months, zones = [], cohorts, gateA, duplicatedAsPost } = data
  const zone = selected >= 0 && zones[selected] ? zones[selected] : data.total

  return (
    <div className="admin-status">
      <Section title="Puerta A · Vigo" note="Semanas seguidas con 3 o más asistentes en la quedada oficial.">
        <div className="admin-tiles">
          <div className="admin-tile">
            <span className="admin-tile__value">{formatCount(gateA?.streakWeeks)}</span>
            <span className="admin-tile__label">de {formatCount(gateA?.goalWeeks)} semanas</span>
          </div>
        </div>
      </Section>

      <Section title="Por ciudad" note="Solo asistencias confirmadas. Activas: con 3 o más asistentes.">
        <ChipRow label="Ciudad" className="admin-metrics__chips">
          <Chip selected={selected === -1} onClick={() => setSelected(-1)}>Todas</Chip>
          {zones.map((item, index) => (
            <Chip key={item.name ?? ''} selected={selected === index} onClick={() => setSelected(index)}>{cityName(item)}</Chip>
          ))}
        </ChipRow>
        <div className="admin-tiles">
          {months.map((month, index) => (
            <div key={month} className="admin-tile">
              <span className="admin-tile__value">{formatCount(zone.uniqueAttendeesByMonth?.[index])}</span>
              <span className="admin-tile__label">Asistentes en {monthLabel(month)}</span>
            </div>
          ))}
        </div>
        <WeekTable
          weeks={weeks}
          caption="Asistentes y quedadas por semana"
          columns={[
            { label: 'Asistentes', values: zone.uniqueAttendees },
            { label: 'Quedadas', values: zone.celebratedEvents },
            { label: 'Activas', values: zone.activeEvents },
            { label: 'Organizan', values: zone.activeOrganizers },
          ]}
        />
      </Section>

      <Section title="Altas" note="Se apuntan en 7 días; van a su primera quedada en 14.">
        <WeekTable
          weeks={weeks}
          caption="Altas por semana"
          columns={[
            { label: 'Altas', values: cohorts?.newUsers },
            { label: 'Se apuntan', values: cohorts?.activated7Days },
            { label: 'Van', values: cohorts?.firstAttendance14Days },
          ]}
        />
      </Section>

      <Section title="Repetición" note="Asistentes de la semana que vuelven en 30 días.">
        <WeekTable
          weeks={weeks}
          caption="Repetición por semana"
          columns={[
            { label: 'Asistentes', values: cohorts?.attendees },
            { label: 'Vuelven', values: cohorts?.returned30Days },
          ]}
        />
      </Section>

      <Section title="Quedadas como publicación" note="Marcadas con «Duplica una quedada». Objetivo: 0.">
        <WeekTable weeks={weeks} caption="Publicaciones que duplican una quedada" columns={[{ label: 'Marcadas', values: duplicatedAsPost }]} />
      </Section>
    </div>
  )
}

/** «Métricas» (T69c): the figures of METRICAS.md per city and ISO week, for ADMIN. Tables of numbers, no charts. */
export default function AdminMetrics() {
  const { data, isPending, error, refetch } = useAdminMetrics()
  const now = useNow()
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
    <AdminScreen title="Métricas">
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
          <p>{denied ? 'No tienes acceso a esta sección.' : 'No se han podido cargar las métricas.'}</p>
          {!denied && <Button variant="ghost" onClick={() => refetch()}>Reintentar</Button>}
        </div>
      )}
      {isPending && !error && <MetricsSkeleton />}
      {data && <Metrics data={data} />}
    </AdminScreen>
  )
}
