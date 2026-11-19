// T49c2: when a new service worker takes over, the app reloads (vite-plugin-pwa, prompt mode). Turning the notifications
// on may have to activate the worker in waiting first, and a reload in the middle would cut the subscription half done.
// While some work holds the gate, the reload waits for it.

let pending = 0
let waiters = []

function release() {
  pending -= 1
  if (pending > 0) return
  const ready = waiters
  waiters = []
  ready.forEach((resolve) => resolve())
}

/** Runs `work` with the reload on hold until it finishes, well or badly. */
export async function holdReload(work) {
  pending += 1
  try {
    return await work()
  } finally {
    release()
  }
}

/** Resolves when nothing holds the reload (at once if nothing does). */
export function whenReloadAllowed() {
  return pending === 0 ? Promise.resolve() : new Promise((resolve) => waiters.push(resolve))
}
