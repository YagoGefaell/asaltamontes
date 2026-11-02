import { useEffect, useState } from 'react'
import { getAdminInvitesRequest } from '../services/admin.service.js'

/**
 * Whether the signed-in user is an ADMIN (invitations are not for MODERATOR, T25a). The backend decides:
 * the invitations list answers 403 to anyone else. Returns 'checking' | 'admin' | 'denied'.
 * With `enabled` false nothing is asked (e.g. she is not even staff).
 */
export function useIsAdmin(enabled = true) {
  const [state, setState] = useState('checking')

  useEffect(() => {
    if (!enabled) return undefined
    let active = true
    getAdminInvitesRequest({ limit: 1 })
      .then(() => active && setState('admin'))
      .catch(() => active && setState('denied'))
    return () => {
      active = false
    }
  }, [enabled])

  return enabled ? state : 'denied'
}
