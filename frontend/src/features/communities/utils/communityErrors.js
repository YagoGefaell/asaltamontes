import i18n from '../../../i18n/index.js'

/** Human wait ("2 horas", "1 minuto") from the seconds of a Retry-After header. */
export function formatWait(seconds) {
  if (!Number.isFinite(seconds) || seconds <= 0) return null
  const wait = (unit, count) => i18n.t(`common.wait.${unit}`, { count })
  if (seconds < 60) return wait('seconds', Math.ceil(seconds))
  if (seconds < 3600) return wait('minutes', Math.ceil(seconds / 60))
  if (seconds < 86400) return wait('hours', Math.ceil(seconds / 3600))
  return wait('days', Math.ceil(seconds / 86400))
}

/** Clear message for the errors of the community screens (T19b): 403, 404, 429 and the rest, in the active language (T131). */
export function communityErrorMessage(error, fallback) {
  const t = (key, values) => i18n.t(`communityErrors.${key}`, values)
  const status = error?.status
  if (status === 429) {
    const wait = formatWait(error.retryAfter)
    return wait ? t('tooManyWait', { wait }) : t('tooMany')
  }
  if (status === 403) return error.message || t('forbidden')
  if (status === 404) return t('notFound')
  if (status === 401) return t('session')
  if (error?.code === 'NETWORK_ERROR' || error?.code === 'TIMEOUT') return t('offline')
  return error?.message || fallback || t('fallback')
}

/** Staff = owner or moderator. */
export const isStaff = (role) => role === 'OWNER' || role === 'MODERATOR'
