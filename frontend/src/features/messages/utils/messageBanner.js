// T55b (D-048): with the app in front of her, a message of another chat shows as a banner at the top instead of a
// push. The conversations provider puts it here; the banner component reads it (useSyncExternalStore).

let current = null
const listeners = new Set()

function emit() {
  listeners.forEach((listener) => listener())
}

/** Shows (or replaces) the banner: { conversationId, title, text, avatarUrl, name } */
export function showMessageBanner(banner) {
  current = { ...banner, key: `${banner.conversationId}:${Date.now()}` }
  emit()
}

export function dismissMessageBanner() {
  if (!current) return
  current = null
  emit()
}

export function subscribeMessageBanner(listener) {
  listeners.add(listener)
  return () => listeners.delete(listener)
}

export function getMessageBanner() {
  return current
}
