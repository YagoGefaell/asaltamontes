import { useCallback, useEffect, useState } from 'react'
import { getEventsRequest } from '../services/events.service.js'
import { isConnectionError } from '../../../lib/api-client.js'
import { monthRange } from '../utils/calendar.js'

// The server caps every page at 50 (spring.data.web.pageable.max-page-size): asking for more just gets 50 (BUG-233)
export const PAGE_SIZE = 50
// Only stops a runaway loop (a server that keeps answering hasMore); 5000 events in a month is far beyond the demo
export const MAX_PAGES = 100

/**
 * Every event of a month (paginated until complete) for the dots of the calendar. `mine` only hers (unused since T56b).
 * `offline`: the error is a request without an answer (T127); `retry` asks for the month again.
 */
export function useMonthEvents(month, mine) {
  const [state, setState] = useState({ events: [], loading: true, error: null, offline: false })
  const [attempt, setAttempt] = useState(0)
  const { year, month: monthIndex } = month

  useEffect(() => {
    let cancelled = false
    setState((s) => ({ ...s, loading: true, error: null, offline: false })) // eslint-disable-line react-hooks/set-state-in-effect
    ;(async () => {
      try {
        const { from, to } = monthRange({ year, month: monthIndex })
        const events = []
        const seen = new Set()
        for (let page = 0; page < MAX_PAGES; page++) {
          const res = await getEventsRequest({ mine, from, to, page, size: PAGE_SIZE })
          if (cancelled) return
          for (const e of res.items) if (!seen.has(e.id)) { seen.add(e.id); events.push(e) }
          if (!res.hasMore || res.items.length === 0) break
        }
        setState({ events, loading: false, error: null, offline: false })
      } catch (err) {
        if (!cancelled) setState({ events: [], loading: false, error: err.message, offline: isConnectionError(err) })
      }
    })()
    return () => { cancelled = true }
  }, [year, monthIndex, mine, attempt])

  const setEvents = useCallback((fn) => setState((s) => ({ ...s, events: fn(s.events) })), [])
  const retry = useCallback(() => setAttempt((n) => n + 1), [])
  return { ...state, setEvents, retry }
}
