import { useCallback, useEffect, useState } from 'react'
import { getZonesRequest } from '../services/zones.service.js'

/** The zones a community may pick (T82), loaded once; `reload` after a failure. */
export function useZones() {
  const [attempt, setAttempt] = useState(0)
  const [result, setResult] = useState({ attempt: -1, zones: [], error: '' })

  useEffect(() => {
    let active = true
    getZonesRequest()
      .then((zones) => active && setResult({ attempt, zones, error: '' }))
      .catch(() => active && setResult({ attempt, zones: [], error: 'No se han podido cargar las zonas.' }))
    return () => {
      active = false
    }
  }, [attempt])

  const reload = useCallback(() => setAttempt((n) => n + 1), [])
  const loading = result.attempt !== attempt
  return { zones: result.zones, loading, error: loading ? '' : result.error, reload }
}
