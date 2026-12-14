// T80c: a button of a notification (public/push-sw.js) marks the route it opens in this cache, so the page knows the
// button was pressed there and not that someone pasted the link. Same name as ACTIONS_CACHE in push-sw.js.
const ACTIONS_CACHE = 'asaltamontes-push-actions'
const MAX_AGE_MS = 10 * 60 * 1000

/** Whether this route (path + query) was just opened by a notification button. The mark is used once. */
export async function consumePushAction(path) {
  try {
    if (typeof caches === 'undefined') return false
    const cache = await caches.open(ACTIONS_CACHE)
    const hit = await cache.match(path)
    if (!hit) return false
    await cache.delete(path)
    const at = Number(await hit.text())
    return Number.isFinite(at) && Date.now() - at < MAX_AGE_MS
  } catch {
    return false
  }
}
