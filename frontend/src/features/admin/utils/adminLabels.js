export const USER_STATUS_LABELS = {
  ACTIVE: 'Activa',
  SUSPENDED: 'Suspendida',
  PENDING_DELETION: 'Pendiente de borrado',
}

export const USER_ROLE_LABELS = {
  USER: 'Usuaria',
  MODERATOR: 'Moderadora',
  ADMIN: 'Administradora',
}

export const SIGN_IN_LABELS = {
  PASSWORD: 'Contraseña',
  GOOGLE: 'Google',
}

export const SUSPENSION_ACTION_LABELS = {
  USER_SUSPENDED: 'Suspendida',
  USER_UNSUSPENDED: 'Reactivada',
}

/**
 * The audit note of a suspension starts with its length in English (`permanent` or `N days`, as AdminReportService
 * stores it); BUG-212 translates that prefix when painting, so stored entries read right too.
 */
export function formatSuspensionNote(note) {
  if (!note) return note
  const match = /^(permanent|(\d+) days?)(?=$|: )/.exec(note)
  if (!match) return note
  const length = match[2] ? `${match[2]} ${Number(match[2]) === 1 ? 'día' : 'días'}` : 'Permanente'
  return length + note.slice(match[0].length)
}

/** Filter chips of the user list; `''` means every status. */
export const USER_STATUS_FILTERS = [
  { id: '', label: 'Todas' },
  { id: 'ACTIVE', label: 'Activas' },
  { id: 'SUSPENDED', label: 'Suspendidas' },
  { id: 'PENDING_DELETION', label: 'En borrado' },
]

const number = new Intl.NumberFormat('es-ES', { useGrouping: 'always' })

export function formatCount(value) {
  return typeof value === 'number' ? number.format(value) : '-'
}

/** «hace menos de 1 min», «hace 3 min», «hace 2 h». `now` is injected so the label can tick without a new request. */
export function formatAgo(iso, now = Date.now()) {
  if (!iso) return ''
  const minutes = Math.floor((now - new Date(iso).getTime()) / 60000)
  if (minutes < 1) return 'hace menos de 1 min'
  if (minutes < 60) return `hace ${minutes} min`
  const hours = Math.floor(minutes / 60)
  if (hours < 48) return `hace ${hours} h`
  return `hace ${Math.floor(hours / 24)} días`
}

export function formatBytes(bytes) {
  if (typeof bytes !== 'number') return '-'
  const gb = bytes / 1024 ** 3
  if (gb >= 1) return `${gb.toLocaleString('es-ES', { maximumFractionDigits: 1 })} GB`
  return `${Math.round(bytes / 1024 ** 2).toLocaleString('es-ES')} MB`
}

export function formatDay(iso) {
  if (!iso) return ''
  return new Date(iso).toLocaleDateString('es-ES', { day: 'numeric', month: 'short', year: 'numeric' })
}

/** `lastActiveOn` is a date (no time): «hoy», «ayer» or the day; null when she has never connected since it exists. */
export function formatLastActive(date, now = new Date()) {
  if (!date) return 'Sin registro'
  const [y, m, d] = date.split('-').map(Number)
  const day = new Date(y, m - 1, d)
  const today = new Date(now.getFullYear(), now.getMonth(), now.getDate())
  const diff = Math.round((today - day) / 86400000)
  if (diff <= 0) return 'hoy'
  if (diff === 1) return 'ayer'
  return day.toLocaleDateString('es-ES', { day: 'numeric', month: 'short', year: 'numeric' })
}

/** «2026-12-14» (a date without time) as a local date, so the day does not move with the zone of the browser. */
function localDate(day) {
  const [year, month, date] = day.split('-').map(Number)
  return new Date(year, month - 1, date)
}

/** Métricas (T69c): a week by its Monday («14 dic»), the current one «Actual». */
export function weekLabel(monday, isCurrent) {
  if (isCurrent) return 'Actual'
  return localDate(monday).toLocaleDateString('es-ES', { day: 'numeric', month: 'short' })
}

/** «2026-12» → «diciembre». */
export function monthLabel(yearMonth) {
  const [year, month] = yearMonth.split('-').map(Number)
  return new Date(year, month - 1, 1).toLocaleDateString('es-ES', { month: 'long' })
}
