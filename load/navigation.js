// SCENARIO 1 — Navigation: login -> home -> events -> event detail (-> communities).
//
//   k6 run -e LT_PASSWORD='...' --summary-export=load/results/navigation.json load/navigation.js
//   Options: -e VUS=100 -e RAMP_MIN=5 -e HOLD_MIN=5 -e THINK=1 -e LOGIN_PER_MIN=3 -e BASE_URL=...
//
// The VUs do NOT log in each time (limit of 5 per minute and IP, see lib/api.js): they use the sessions of
// prepare-tokens.js. The login itself is measured by a small separate scenario (LOGIN_PER_MIN, default 3, never over
// the limit) with accounts that are not in the pool.
import { check } from 'k6';
import exec from 'k6/execution';

import { HOLD_MIN, PASSWORD, POOL, RAMP_MIN, THRESHOLDS, VUS, requirePassword } from './lib/config.js';
import { get, getAll, login, session, think, userName } from './lib/api.js';
import { loadUsers } from './lib/users.js';

const users = loadUsers(open('./data/tokens.json'));
const LOGIN_PER_MIN = Number(__ENV.LOGIN_PER_MIN || 3);
const TOTAL_MIN = RAMP_MIN + HOLD_MIN + 1;

const scenarios = {
  browse: {
    executor: 'ramping-vus',
    exec: 'browse',
    startVUs: 0,
    stages: [
      { duration: `${RAMP_MIN}m`, target: VUS },
      { duration: `${HOLD_MIN}m`, target: VUS },
      { duration: '30s', target: 0 },
    ],
    gracefulRampDown: '30s',
  },
};
if (LOGIN_PER_MIN > 0) {
  scenarios.login_sample = {
    executor: 'constant-arrival-rate',
    exec: 'loginSample',
    rate: LOGIN_PER_MIN,
    timeUnit: '1m',
    duration: `${TOTAL_MIN}m`,
    preAllocatedVUs: 2,
    maxVUs: 4,
  };
}

export const options = {
  scenarios,
  thresholds: THRESHOLDS,
  summaryTrendStats: ['avg', 'med', 'p(90)', 'p(95)', 'p(99)', 'max'],
};

export function setup() {
  requirePassword();
}

function pick(list) {
  return list[Math.floor(Math.random() * list.length)];
}

/** One visit: home, events (list and detail), communities. */
export function browse() {
  const me = session(users);

  // Home: the feed, the suggestions, the counters (the browser asks for them in parallel)
  const home = getAll(me.access, [
    ['/api/users/me', '/api/users/me'],
    ['/api/feed?limit=20', '/api/feed'],
    ['/api/recommendations/users?limit=6', '/api/recommendations/users'],
    ['/api/recommendations/communities?limit=6', '/api/recommendations/communities'],
    ['/api/notifications/unread-count', '/api/notifications/unread-count'],
    ['/api/conversations', '/api/conversations'],
  ]);
  check(home, { 'home: every request 200': (rs) => rs.every((r) => r.status === 200) });
  think(4);

  // Events: list (any of the first pages), then the detail and the attendees of one
  const list = get(me.access, `/api/events?size=20&page=${Math.floor(Math.random() * 3)}`, '/api/events');
  check(list, { 'events 200': (r) => r.status === 200 });
  think(3);
  const events = list.status === 200 ? list.json('content') : [];
  if (events.length > 0) {
    const id = pick(events).id;
    const detail = get(me.access, `/api/events/${id}`, '/api/events/{id}');
    check(detail, { 'event detail 200': (r) => r.status === 200 });
    const attendees = get(me.access, `/api/events/${id}/attendees?size=20`, '/api/events/{id}/attendees');
    check(attendees, { 'attendees 200': (r) => r.status === 200 });
    think(4);
  }

  // Communities: list, one community, my communities
  const communities = get(me.access, '/api/communities?size=20', '/api/communities');
  check(communities, { 'communities 200': (r) => r.status === 200 });
  think(2);
  const found = communities.status === 200 ? communities.json('content') : [];
  if (found.length > 0) {
    const detail = get(me.access, `/api/communities/${pick(found).slug}`, '/api/communities/{slug}');
    check(detail, { 'community 200': (r) => r.status === 200 });
  }
  const mine = get(me.access, '/api/communities/me?size=20', '/api/communities/me');
  check(mine, { 'my communities 200': (r) => r.status === 200 });
  think(5);
}

/** A real login (bcrypt), spaced out below the limit. Uses accounts that are not in the pool. */
export function loginSample() {
  const username = userName(POOL + 1 + (exec.scenario.iterationInTest % 100));
  const result = login(username, PASSWORD);
  check(result, { 'login returned tokens': (s) => s !== null });
}
