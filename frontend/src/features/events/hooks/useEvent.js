import { useState, useEffect, useCallback, useRef } from 'react'
import { getEventRequest } from '../services/events.service.js'
import { isConnectionError } from '../../../lib/api-client.js'

/**
 * One event by id; `setEvent` lets the attendance button apply optimistic changes. `origin` (T69a) goes only with the
 * first load of each event, which is the view the server measures; `refetch` never sends it.
 * `offline`: the error is a request without an answer (T127).
 */
export function useEvent(eventId, { origin } = {}) {
  const [event, setEvent] = useState(null)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState(null)
  const [offline, setOffline] = useState(false)

  // Only the answer to the latest request counts (the id can change while one is in flight)
  const requestRef = useRef(0)
  const viewedRef = useRef(null)
  const originRef = useRef(origin)

  const load = useCallback(async () => {
    const requestId = ++requestRef.current
    setLoading(true)
    setError(null)
    setOffline(false)
    try {
      const first = viewedRef.current !== eventId
      viewedRef.current = eventId
      const loaded = await getEventRequest(eventId, first ? { origin: originRef.current } : undefined)
      if (requestId === requestRef.current) setEvent(loaded)
    } catch (err) {
      if (requestId !== requestRef.current) return
      setEvent(null)
      setError(err.message)
      setOffline(isConnectionError(err))
    } finally {
      if (requestId === requestRef.current) setLoading(false)
    }
  }, [eventId])

  useEffect(() => {
    load()
  }, [load])

  return { event, setEvent, loading, error, offline, refetch: load }
}
