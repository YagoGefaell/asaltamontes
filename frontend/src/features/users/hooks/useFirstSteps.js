import { useCallback, useEffect, useState } from 'react'
import { dismissFirstStepsRequest, getFirstStepsRequest } from '../services/users.service.js'

const HIDDEN = { visible: false, photo: false, bio: false, zone: false, community: false, event: false }

/**
 * «Primeros pasos» of her profile (T86a, D-069). The server says whether it shows and which steps are done; it is asked again
 * every time her profile opens, so a step done elsewhere (joining a community, «Voy») is already ticked on the way back.
 * Until it answers, or if it fails, there is no card: the profile never waits for it.
 */
export function useFirstSteps() {
  const [steps, setSteps] = useState(HIDDEN)

  useEffect(() => {
    let active = true
    getFirstStepsRequest()
      .then((data) => active && data && setSteps({ ...HIDDEN, ...data }))
      .catch(() => {})
    return () => {
      active = false
    }
  }, [])

  const markZone = useCallback(() => setSteps((previous) => ({ ...previous, zone: true })), [])

  // Closed at once; if the server does not hear it, the card simply comes back next time
  const dismiss = useCallback(() => {
    setSteps((previous) => ({ ...previous, visible: false }))
    dismissFirstStepsRequest().catch(() => {})
  }, [])

  const visible = steps.visible && !(steps.photo && steps.bio && steps.zone && steps.community && steps.event)
  return { ...steps, visible, markZone, dismiss }
}
