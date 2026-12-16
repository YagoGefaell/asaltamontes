import { useCallback, useEffect, useState } from 'react'
import { dismissFirstStepsRequest, getFirstStepsRequest } from '../services/users.service.js'

export const STEPS = ['photo', 'bio', 'zone', 'community', 'event']
const HIDDEN = { visible: false, photo: false, bio: false, zone: false, community: false, event: false }

// T101: the steps she has already seen done, one key per user in this browser (kept on reload, removed on logout)
export const seenKey = (username) => `asaltamontes.firstStepsSeen.${username}`

// localStorage can throw (private window, blocked site data) or hold garbage: never break the profile for it
function readSeen(key) {
  if (!key) return []
  try {
    const parsed = JSON.parse(window.localStorage.getItem(key) ?? '[]')
    return Array.isArray(parsed) ? parsed.filter((step) => STEPS.includes(step)) : []
  } catch {
    return []
  }
}

function writeSeen(key, steps) {
  if (!key) return
  try {
    window.localStorage.setItem(key, JSON.stringify(steps))
  } catch {
    // ignored: at worst a done step is shown once more
  }
}

/**
 * «Primeros pasos» of her profile (T86a, T101, D-069). The server says whether it shows and which steps are done; it is
 * asked again every time her profile opens, so a step done elsewhere (joining a community, «Voy») is already ticked on
 * the way back. Until it answers, or if it fails, there is no card: the profile never waits for it.
 *
 * A done step is shown ticked once and is gone the next time (`gone`): this browser remembers which ones she saw done.
 * When all of them are done and she has seen them, the card closes for good on the server, as with its cross.
 */
export function useFirstSteps(username) {
  const [steps, setSteps] = useState(HIDDEN)
  const [gone, setGone] = useState([])
  const key = username ? seenKey(username) : null

  useEffect(() => {
    let active = true
    getFirstStepsRequest()
      .then((data) => {
        if (!active || !data) return
        const loaded = { ...HIDDEN, ...data }
        const done = STEPS.filter((step) => loaded[step])
        const seen = readSeen(key)
        const alreadySeen = done.filter((step) => seen.includes(step))
        if (loaded.visible && done.length === STEPS.length && alreadySeen.length === STEPS.length) {
          dismissFirstStepsRequest().catch(() => {})
          return
        }
        // Only what is done now: a step undone (she left the event) shows again, and ticked once more when redone
        if (loaded.visible) writeSeen(key, done)
        setGone(alreadySeen)
        setSteps(loaded)
      })
      .catch(() => {})
    return () => {
      active = false
    }
  }, [key])

  const markZone = useCallback(() => {
    setSteps((previous) => {
      const next = { ...previous, zone: true }
      writeSeen(key, STEPS.filter((step) => next[step]))
      return next
    })
  }, [key])

  // Closed at once; if the server does not hear it, the card simply comes back next time
  const dismiss = useCallback(() => {
    setSteps((previous) => ({ ...previous, visible: false }))
    dismissFirstStepsRequest().catch(() => {})
  }, [])

  return { ...steps, gone, markZone, dismiss }
}
