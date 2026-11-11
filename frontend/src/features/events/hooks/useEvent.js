import { useState, useEffect, useCallback, useRef } from 'react'
import { getEventRequest } from '../services/events.service.js'

/** One event by id; `setEvent` lets the attendance button apply optimistic changes. */
export function useEvent(eventId) {
  const [event, setEvent] = useState(null)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState(null)

  // Only the answer to the latest request counts (the id can change while one is in flight)
  const requestRef = useRef(0)

  const load = useCallback(async () => {
    const requestId = ++requestRef.current
    setLoading(true)
    setError(null)
    try {
      const loaded = await getEventRequest(eventId)
      if (requestId === requestRef.current) setEvent(loaded)
    } catch (err) {
      if (requestId !== requestRef.current) return
      setEvent(null)
      setError(err.message)
    } finally {
      if (requestId === requestRef.current) setLoading(false)
    }
  }, [eventId])

  useEffect(() => {
    load()
  }, [load])

  return { event, setEvent, loading, error, refetch: load }
}
