import { useEffect, useState } from 'react'
import { getSimilarEventsRequest } from '../services/events.service.js'

// She may still be moving the pin or typing the time: ask once she stops
const DEBOUNCE_MS = 500

/**
 * T78: the published events near that place and time, for the notice in the form. Nothing until there are a start and
 * a point; a failure is silent (it is only a notice, it never stops her).
 */
export function useSimilarEvents(startsAt, latitude, longitude) {
  const [found, setFound] = useState({ key: null, events: [] })
  const ready = Boolean(startsAt) && latitude != null && longitude != null
  const key = ready ? `${startsAt}|${latitude}|${longitude}` : null

  useEffect(() => {
    if (!ready) return undefined
    let active = true
    const timer = setTimeout(() => {
      getSimilarEventsRequest({ startsAt, latitude, longitude })
        .then((events) => { if (active) setFound({ key, events }) })
        .catch(() => { if (active) setFound({ key, events: [] }) })
    }, DEBOUNCE_MS)
    return () => {
      active = false
      clearTimeout(timer)
    }
  }, [ready, key, startsAt, latitude, longitude])

  // What was found for another time or place is not shown while the new one is asked
  return found.key === key && key ? found.events : []
}
