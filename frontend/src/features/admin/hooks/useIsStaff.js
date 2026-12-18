import { useAuth } from '../../auth/hooks/useAuth.js'

/**
 * Whether the signed-in user can use the moderation panel (ADMIN or MODERATOR). Read from her own /api/users/me
 * (T119), so nothing is asked to /api/admin: the backend still decides on every request and answers 403 to anyone
 * else. Returns 'checking' (her account is not loaded yet) | 'staff' | 'denied'.
 */
export function useIsStaff() {
  const { currentUser } = useAuth()
  if (!currentUser) return 'checking'
  return currentUser.role === 'ADMIN' || currentUser.role === 'MODERATOR' ? 'staff' : 'denied'
}
