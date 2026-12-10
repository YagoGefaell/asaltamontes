import { useState, useRef, useCallback } from 'react'
import { joinEventRequest, leaveEventRequest, maybeEventRequest } from '../services/events.service.js'
import { isFull } from '../utils/eventFormat.js'

/** What the event looks like if the join/leave works (the server confirms it afterwards). */
export function optimisticEvent(event, action) {
  const wasGoing = event.myStatus === 'GOING'
  const wasMaybe = event.myStatus === 'MAYBE'
  // T62a: «Puede que sí» is counted apart and takes no place
  const maybeCount = Math.max(0, (event.maybeCount ?? 0) + (action === 'maybe' && !wasMaybe ? 1 : 0) - (action !== 'maybe' && wasMaybe ? 1 : 0))
  if (action === 'join') {
    if (wasGoing) return event
    const status = isFull(event) ? 'WAITLIST' : 'GOING'
    return { ...event, myStatus: status, maybeCount, attendeeCount: event.attendeeCount + (status === 'GOING' ? 1 : 0) }
  }
  const attendeeCount = Math.max(0, event.attendeeCount - (wasGoing ? 1 : 0))
  if (action === 'maybe') return { ...event, myStatus: 'MAYBE', maybeCount, attendeeCount }
  return { ...event, myStatus: 'CANCELLED', maybeCount, attendeeCount }
}

function request(action, eventId, origin) {
  if (action === 'join') return joinEventRequest(eventId, origin)
  return action === 'maybe' ? maybeEventRequest(eventId, origin) : leaveEventRequest(eventId, origin)
}

/**
 * Join/leave with optimistic update and rollback. `event` and `onChange(event)` belong to the owner of the
 * event (the detail page); onChange gets the optimistic event, then the server's, or the previous one on error.
 * useOptimisticToggle does not fit: there are three outcomes (GOING / WAITLIST / out) and the server decides.
 * `origin` (T69a): where she came from, measured with the change.
 */
export function useEventAttendance(event, onChange, { onError, origin } = {}) {
  const [pending, setPending] = useState(false)
  const busyRef = useRef(false)

  const run = useCallback(
    async (action) => {
      if (busyRef.current || !event) return
      busyRef.current = true
      setPending(true)
      const previous = event
      onChange(optimisticEvent(previous, action))
      try {
        const confirmed = await request(action, previous.id, origin)
        // 204 (no body) when a block hides the event: keep what she sees (she is out)
        onChange(confirmed?.id ? confirmed : optimisticEvent(previous, action))
      } catch (err) {
        onChange(previous)
        onError?.(err.message)
      } finally {
        busyRef.current = false
        setPending(false)
      }
    },
    [event, onChange, onError, origin],
  )

  const join = useCallback(() => run('join'), [run])
  const leave = useCallback(() => run('leave'), [run])
  const maybe = useCallback(() => run('maybe'), [run])

  return { pending, join, leave, maybe }
}
