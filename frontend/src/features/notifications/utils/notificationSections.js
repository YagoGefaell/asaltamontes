// T117: dos cubos, «Nuevas» (las no leídas al entrar) y «Anteriores», en lugar de tramos de fechas con 1-2 elementos.
import i18n from '../../../i18n/index.js'

export const SECTIONS = [{ key: 'new' }, { key: 'older' }]

const sectionLabel = (key) => i18n.t(`notifications.sections.${key}`)

/**
 * Reparte las notificaciones (más nueva primero) en «Nuevas» y «Anteriores», manteniendo el orden dentro de cada una.
 * Las cabeceras solo tienen sentido si hay de los dos tipos: con uno solo devuelve una sección sin `label`.
 * Se recalcula con toda la lista, así que una página nueva del scroll infinito continúa «Anteriores» sin repetirla.
 */
export function groupByFreshness(notifications, isNew) {
  const fresh = notifications.filter(isNew)
  const older = notifications.filter((notification) => !isNew(notification))
  if (fresh.length === 0 || older.length === 0) {
    return notifications.length === 0 ? [] : [{ key: fresh.length > 0 ? 'new' : 'older', label: null, items: notifications }]
  }
  return [
    { ...SECTIONS[0], label: sectionLabel('new'), items: fresh },
    { ...SECTIONS[1], label: sectionLabel('older'), items: older },
  ]
}

const FOLLOW_BACK_DAYS = 30

/** T113: el botón de seguir de vuelta solo sale en los avisos de los últimos 30 días; en los antiguos, sobra. */
export function isRecentForFollowBack(createdAt, now = Date.now()) {
  const time = new Date(createdAt).getTime()
  return Number.isFinite(time) && now - time < FOLLOW_BACK_DAYS * 24 * 60 * 60 * 1000
}
