import { useAuth } from '../../auth/hooks/useAuth.js'

/**
 * Whether the signed-in user is an ADMIN (invitations are not for MODERATOR, T25a). Read from her own /api/users/me
 * (T119); the backend still answers 403 to anyone else. Returns 'checking' | 'admin' | 'denied'.
 * With `enabled` false the answer is 'denied' (e.g. she is not even staff).
 */
export function useIsAdmin(enabled = true) {
  const { currentUser } = useAuth()
  if (!enabled) return 'denied'
  if (!currentUser) return 'checking'
  return currentUser.role === 'ADMIN' ? 'admin' : 'denied'
}
