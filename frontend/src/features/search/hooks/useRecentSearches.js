import { useCallback, useState } from 'react'

export const RECENT_KEY = 'asaltamontes.recentSearches'
export const MAX_RECENTS = 8

// One list per user: if a session expires without logout and someone else signs in, she does not see them (BUG-96).
// storage.clearAppData keeps these keys on reload and removes them on logout.
export const recentKey = (username) => `${RECENT_KEY}.${username}`

// localStorage can throw (private window, blocked site data) or hold garbage: never break the page for it
function read(key) {
  if (!key) return []
  try {
    const parsed = JSON.parse(window.localStorage.getItem(key) ?? '[]')
    return Array.isArray(parsed) ? parsed.filter((t) => typeof t === 'string' && t.trim()).slice(0, MAX_RECENTS) : []
  } catch {
    return []
  }
}

function write(key, list) {
  if (!key) return
  try {
    window.localStorage.setItem(key, JSON.stringify(list))
  } catch {
    // ignored: recents are a convenience
  }
}

/** Last searches of this user in this browser (most recent first, no duplicates). Empty until her username is known. */
export function useRecentSearches(username) {
  const key = username ? recentKey(username) : null
  const [stored, setStored] = useState(() => ({ key, list: read(key) }))
  // The username arrives after the first render (or changes): reload her list
  if (stored.key !== key) setStored({ key, list: read(key) })

  const update = useCallback((change) => {
    setStored((prev) => {
      if (!prev.key) return prev
      const list = change(prev.list)
      write(prev.key, list)
      return { ...prev, list }
    })
  }, [])

  const add = useCallback((term) => {
    const clean = (term ?? '').trim()
    if (clean.length < 2) return
    update((prev) => [clean, ...prev.filter((t) => t.toLowerCase() !== clean.toLowerCase())].slice(0, MAX_RECENTS))
  }, [update])

  const remove = useCallback((term) => update((prev) => prev.filter((t) => t !== term)), [update])

  const clear = useCallback(() => update(() => []), [update])

  return { recents: stored.key === key ? stored.list : [], add, remove, clear }
}
