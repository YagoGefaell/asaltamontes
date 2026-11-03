// SCENARIO 3 — Burst of sign-ups to a popular event: all the VUs at once join/leave the same event (capacity 60 in the
// seed, so most end up on the waitlist and every "leave" moves someone up). It is the worst case for the row lock of
// the event (join, leave and the creation of its chat take the same lock).
//
//   k6 run -e LT_PASSWORD='...' --summary-export=load/results/event-burst.json load/event-burst.js
//   Options: -e VUS=100 -e BURST_S=90 -e POPULAR_EVENT_ID=<uuid> -e THINK=1 -e BASE_URL=...
//
// setup() first gets the access tokens of ALL the VUs (spaced out, ~4 minutes for 100: limit of refreshes per IP), so
// that the burst really starts with every VU at the same time. The tokens last 15 minutes (JWT_EXPIRATION_MS).
import { check } from 'k6';

import { POPULAR_EVENT_ID, THRESHOLDS, VUS } from './lib/config.js';
import { get, post, prepareSessions, session, think } from './lib/api.js';
import { joinGoing, joinWaitlist } from './lib/metrics.js';
import { loadUsers } from './lib/users.js';

const users = loadUsers(open('./data/tokens.json'));
const BURST_S = Number(__ENV.BURST_S || 90);

export const options = {
  setupTimeout: '15m',
  scenarios: {
    burst: { executor: 'constant-vus', vus: VUS, duration: `${BURST_S}s`, gracefulStop: '10s' },
  },
  thresholds: THRESHOLDS,
  summaryTrendStats: ['avg', 'med', 'p(90)', 'p(95)', 'p(99)', 'max'],
};

export function setup() {
  return prepareSessions(users, VUS);
}

export default function (prepared) {
  const me = session(prepared);
  const id = POPULAR_EVENT_ID;

  const join = post(me.access, `/api/events/${id}/join`, '/api/events/{id}/join');
  const joined = check(join, {
    'join 200': (r) => r.status === 200,
    'join returns GOING or WAITLIST': (r) => r.status === 200 && ['GOING', 'WAITLIST'].includes(r.json('myStatus')),
  });
  if (joined) {
    (join.json('myStatus') === 'GOING' ? joinGoing : joinWaitlist).add(1);
  }

  const detail = get(me.access, `/api/events/${id}`, '/api/events/{id}');
  check(detail, {
    'detail 200': (r) => r.status === 200,
    // The capacity is never exceeded, however many join at once
    'attendeeCount <= capacity': (r) => r.status !== 200 || r.json('attendeeCount') <= r.json('capacity'),
  });
  think(0.5);

  const leave = post(me.access, `/api/events/${id}/leave`, '/api/events/{id}/leave');
  check(leave, { 'leave 200': (r) => r.status === 200 });
  think(1);
}
