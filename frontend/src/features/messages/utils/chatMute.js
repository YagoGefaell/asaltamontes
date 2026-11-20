// T55c (D-049): a chat can be muted for 8 hours, a week or for good. The server sends `mute: { muted, forever,
// mutedUntil }`; the app also checks the end itself, so a mute that ends while the list is open stops counting.

export const MUTE_OPTIONS = [
  { duration: '8h', label: '8 horas' },
  { duration: '1w', label: '1 semana' },
  { duration: 'forever', label: 'Siempre' },
]

export function isMuted(chat, now = Date.now()) {
  const mute = chat?.mute
  if (!mute?.muted) return false
  if (mute.forever) return true
  const end = Date.parse(mute.mutedUntil)
  return Number.isFinite(end) && end > now
}

/** «Silenciado», «Silenciado hasta las 18:30» or «Silenciado hasta el 27 nov.», in her locale and time zone. */
export function muteText(chat, now = new Date()) {
  if (!isMuted(chat, now.getTime())) return ''
  if (chat.mute.forever) return 'Silenciado'
  const end = new Date(chat.mute.mutedUntil)
  const sameDay = end.toDateString() === now.toDateString()
  const when = sameDay
    ? `las ${new Intl.DateTimeFormat(undefined, { hour: '2-digit', minute: '2-digit' }).format(end)}`
    : `el ${new Intl.DateTimeFormat(undefined, { day: 'numeric', month: 'short' }).format(end)}`
  return `Silenciado hasta ${when}`
}
