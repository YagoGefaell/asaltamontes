// T40a: Notificaciones por fechas, como Instagram. Los días se cuentan en la zona horaria del dispositivo (BUG-063).
export const SECTIONS = [
  { key: 'today', label: 'Hoy' },
  { key: 'yesterday', label: 'Ayer' },
  { key: 'week', label: 'Últimos 7 días' },
  { key: 'month', label: 'Últimos 30 días' },
  { key: 'older', label: 'Anteriores' },
]

const startOfDay = (date) => new Date(date.getFullYear(), date.getMonth(), date.getDate())

/** Sección de una fecha: días naturales completos hasta ahora (hoy, ayer, 2–7 días atrás, 8–30 y el resto). */
export function sectionKeyOf(iso, now = new Date()) {
  const days = Math.round((startOfDay(now) - startOfDay(new Date(iso))) / 86_400_000)
  if (days <= 0) return 'today' // también una fecha algo adelantada por el reloj
  if (days === 1) return 'yesterday'
  if (days <= 7) return 'week'
  if (days <= 30) return 'month'
  return 'older'
}

/**
 * Reparte las notificaciones (más nueva primero) en secciones, sin pintar las vacías. Se recalcula con toda la lista,
 * así que una página nueva del scroll infinito continúa la sección en curso sin repetir su cabecera.
 */
export function groupByDate(notifications, now = new Date()) {
  const buckets = new Map(SECTIONS.map((section) => [section.key, []]))
  for (const notification of notifications) buckets.get(sectionKeyOf(notification.createdAt, now)).push(notification)
  return SECTIONS.filter((section) => buckets.get(section.key).length > 0)
    .map((section) => ({ ...section, items: buckets.get(section.key) }))
}
