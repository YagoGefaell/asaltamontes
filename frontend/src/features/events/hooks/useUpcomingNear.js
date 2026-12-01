import { useCallback, useEffect, useState } from 'react'
import { getUpcomingNearRequest } from '../services/events.service.js'

/**
 * «Próximas cerca de ti» for the strip of Home (T59b). `hasZone` is false when the API looked only at her communities
 * (no zone saved). `reload` asks again, e.g. after she saves her zone.
 */
export function useUpcomingNear() {
  const [state, setState] = useState({ events: [], hasZone: true, loading: true, error: null })
  const [attempt, setAttempt] = useState(0)

  useEffect(() => {
    let active = true
    getUpcomingNearRequest()
      .then((data) => {
        if (!active) return
        setState({
          events: Array.isArray(data?.events) ? data.events : [],
          hasZone: data?.radiusKm != null,
          loading: false,
          error: null,
        })
      })
      .catch((error) => {
        if (active) setState((previous) => ({ ...previous, loading: false, error }))
      })
    return () => {
      active = false
    }
  }, [attempt])

  const reload = useCallback(() => setAttempt((n) => n + 1), [])
  return { ...state, reload }
}
