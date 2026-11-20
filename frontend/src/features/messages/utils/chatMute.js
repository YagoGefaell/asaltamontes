// T55c (D-049): a chat can be muted, on or off (Yago, 2026-11-20: no durations). The server sends
// `mute: { muted, forever, mutedUntil }`; the app also checks an end date, in case one comes back.

export function isMuted(chat, now = Date.now()) {
  const mute = chat?.mute
  if (!mute?.muted) return false
  if (mute.forever || !mute.mutedUntil) return true
  const end = Date.parse(mute.mutedUntil)
  return Number.isFinite(end) && end > now
}
