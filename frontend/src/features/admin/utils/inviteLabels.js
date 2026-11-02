export const INVITE_STATUS_LABELS = {
  ACTIVE: 'Activa',
  EXPIRED: 'Caducada',
  EXHAUSTED: 'Agotada',
  REVOKED: 'Revocada',
}

/** The link to send by message: the registration form opens with the code already in place. */
export function inviteLink(code, origin = window.location.origin) {
  return `${origin}/register?invite=${encodeURIComponent(code)}`
}

export function formatDate(iso) {
  if (!iso) return ''
  return new Date(iso).toLocaleDateString('es-ES', { day: 'numeric', month: 'short', year: 'numeric' })
}
