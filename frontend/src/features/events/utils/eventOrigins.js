/**
 * T69a: where she came from to an event. It travels in the router state of the link (`{ origin }`) and the detail page
 * sends it with the requests it already makes; the server measures it. The same closed list as the backend (EventOrigin).
 */
export const EVENT_ORIGINS = {
  HOME: 'HOME',
  EVENTS: 'EVENTS',
  MAP: 'MAP',
  NOTIFICATION: 'NOTIFICATION',
  LINK: 'LINK',
  COMMUNITY: 'COMMUNITY',
  PROFILE: 'PROFILE',
  SEARCH: 'SEARCH',
  OTHER: 'OTHER',
}

/** The router state that carries the origin, or undefined without one. */
export function originState(origin) {
  return origin ? { origin } : undefined
}
