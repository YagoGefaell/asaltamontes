import { intlLocale } from '../../../i18n/locale.js'
import i18n from '../../../i18n/index.js'
/** «2026-12-14» (the Monday of an ISO week) → «14 dic»; the current week, «Esta semana» (T69c-2). */
export function weekLabel(monday, isCurrent) {
  if (isCurrent) return i18n.t('moderation.figures.thisWeek')
  const [year, month, day] = monday.split('-').map(Number)
  // A date never breaks in two lines; «Esta semana» may, on a narrow screen
  return new Date(year, month - 1, day).toLocaleDateString(intlLocale(), { day: 'numeric', month: 'short' }).replace(/ /g, '\u00a0')
}
