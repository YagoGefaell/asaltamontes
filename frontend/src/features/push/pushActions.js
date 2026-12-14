// T80c: a button of a notification (public/push-sw.js) remembers, in the worker, the route it opened. The page asks it
// whether its route was opened by that button, so a pasted link does nothing by itself. Same name as in push-sw.js.
const ACTION_MESSAGE = 'asaltamontes:push-action'
const READY_TIMEOUT_MS = 2000
const ANSWER_TIMEOUT_MS = 2000

/** Whether this route (path + query) was just opened by a notification button. The worker answers yes once. */
export async function consumePushAction(path, nav = globalThis.navigator) {
  try {
    if (!nav?.serviceWorker || typeof MessageChannel === 'undefined') return false
    const registration = await Promise.race([
      nav.serviceWorker.ready,
      new Promise((resolve) => setTimeout(() => resolve(null), READY_TIMEOUT_MS)),
    ])
    const worker = registration?.active
    if (!worker?.postMessage) return false
    return await new Promise((resolve) => {
      const channel = new MessageChannel()
      const finish = (used) => {
        clearTimeout(timer)
        channel.port1.close()
        resolve(used)
      }
      const timer = setTimeout(() => finish(false), ANSWER_TIMEOUT_MS)
      channel.port1.onmessage = (event) => finish(event.data?.type === ACTION_MESSAGE && event.data.used === true)
      worker.postMessage({ type: ACTION_MESSAGE, path }, [channel.port2])
    })
  } catch {
    return false
  }
}
