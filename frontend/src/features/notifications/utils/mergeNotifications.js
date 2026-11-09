const time = (item) => new Date(item?.createdAt).getTime() || 0

/**
 * Same ids appear once; the list keeps its order (newest first). A grouped notification (T40c) keeps its id while it
 * grows: when a newer version of one we already hold comes in, it replaces the old row and goes to the top.
 */
export function mergeNotifications(current, incoming) {
  const held = new Map(current.map((item) => [item.id, item]))
  const raised = []
  const appended = []
  const replaced = new Set()
  for (const item of incoming) {
    const old = held.get(item.id)
    if (!old) {
      if (!appended.some((other) => other.id === item.id)) appended.push(item)
    } else if (time(item) > time(old) && !replaced.has(item.id)) {
      replaced.add(item.id)
      raised.push(item)
    }
  }
  return [...raised, ...current.filter((item) => !replaced.has(item.id)), ...appended]
}

/** A notification pushed over WebSocket: new, or a newer version of a group we hold. Either way it goes first. */
export function upsertNotification(current, notification) {
  return [notification, ...current.filter((item) => item.id !== notification.id)]
}
