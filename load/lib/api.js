// HTTP helpers and sessions of the virtual users.
//
// Why sessions come from the refresh token and not from a login per VU: POST /auth/login is limited to 5 per minute
// per IP (and per username) and POST /auth/refresh to 30 per minute per IP, and all the VUs run from the SAME IP (the
// laptop). So the pool is logged in ONCE and slowly (prepare-tokens.js, 4 per minute) and the scenarios only trade
// those refresh tokens (valid 7 days, not rotated) for access tokens, at a pace below the limit. The backend is not
// modified or relaxed in any way.
import http from 'k6/http';
import { check, sleep } from 'k6';
import encoding from 'k6/encoding';
import exec from 'k6/execution';

import { BASE_URL, THINK } from './config.js';
import { rateLimited, serverErrors } from './metrics.js';

export function userName(n) {
  return 'lt_u' + String(n).padStart(5, '0');
}

/** Counts 5xx (and network failures, status 0) and 429s of ANY request. */
export function track(res) {
  if (res.status >= 500 || res.status === 0) {
    serverErrors.add(1);
  }
  if (res.status === 429) {
    rateLimited.add(1);
  }
  return res;
}

/** Pause of a person reading: `seconds` +-50%, scaled by THINK. */
export function think(seconds) {
  const wait = seconds * THINK * (0.5 + Math.random());
  if (wait > 0) {
    sleep(wait);
  }
}

function params(token, name, body) {
  const headers = { Accept: 'application/json' };
  if (token) {
    headers.Authorization = `Bearer ${token}`;
  }
  if (body !== undefined) {
    headers['Content-Type'] = 'application/json';
  }
  return { headers, tags: { kind: 'api', name } };
}

/** GET with the access token. `name` groups the metrics ("GET /api/events/{id}" instead of one series per UUID). */
export function get(token, path, name) {
  return track(http.get(BASE_URL + path, params(token, `GET ${name || path}`)));
}

export function post(token, path, name, body) {
  return track(http.post(BASE_URL + path, JSON.stringify(body === undefined ? {} : body), params(token, `POST ${name || path}`, body || {})));
}

/** Several GETs in parallel, like the browser when a page loads: [[path, name], ...]. */
export function getAll(token, items) {
  const responses = http.batch(items.map(([path, name]) => ['GET', BASE_URL + path, null, params(token, `GET ${name || path}`)]));
  return responses.map(track);
}

/** Real login (bcrypt). Returns { access, refreshToken } or null. Keep the rate low: 5 per minute and IP. */
export function login(username, password) {
  const res = track(http.post(`${BASE_URL}/auth/login`, JSON.stringify({ username, password }), {
    headers: { 'Content-Type': 'application/json' },
    jar: new http.CookieJar(),
    tags: { kind: 'login', name: 'POST /auth/login' },
  }));
  const ok = check(res, { 'login 200': (r) => r.status === 200 });
  const cookie = res.cookies.refreshToken && res.cookies.refreshToken[0];
  if (!ok || !cookie) {
    return null;
  }
  return { access: res.json('accessToken'), refreshToken: cookie.value };
}

function expiration(jwt) {
  const payload = JSON.parse(encoding.b64decode(jwt.split('.')[1], 'rawurl', 's'));
  return payload.exp;
}

/** Trades the refresh token for an access token. Waits (Retry-After) if the IP is over the limit. */
export function refresh(refreshToken) {
  for (let attempt = 0; attempt < 6; attempt++) {
    const res = track(http.post(`${BASE_URL}/auth/refresh`, null, {
      headers: { Cookie: `refreshToken=${refreshToken}` },
      jar: new http.CookieJar(),
      tags: { kind: 'auth', name: 'POST /auth/refresh' },
    }));
    if (res.status === 200) {
      const access = res.json('accessToken');
      return { access, exp: expiration(access) };
    }
    if (res.status === 429) {
      sleep(Number(res.headers['Retry-After'] || 5) + 1);
      continue;
    }
    return null;
  }
  return null;
}

function renew(state) {
  const fresh = refresh(state.refreshToken);
  if (!fresh) {
    exec.test.abort(`Cannot get an access token for ${state.username}: expired refresh token? Run prepare-tokens.js again`);
  }
  state.access = fresh.access;
  state.exp = fresh.exp;
}

let current = null;

/**
 * Session of THIS virtual user: user number (__VU - 1) % users.length of the list, with a valid access token (renewed
 * when less than a minute is left). `users` is the content of data/tokens.json (or what setup() prepared).
 */
export function session(users) {
  const user = users[(__VU - 1) % users.length];
  if (!current || current.username !== user.username) {
    current = { username: user.username, refreshToken: user.refreshToken, access: user.access || null, exp: user.exp || 0 };
  }
  if (!current.access || current.exp - Date.now() / 1000 < 60) {
    renew(current);
  }
  return current;
}

/**
 * For setup(): gets the access tokens of the first `count` users BEFORE the load starts, spaced out so as not to pass
 * the limit of refreshes per IP (27 per minute), so that the scenario can start with every VU at once.
 */
export function prepareSessions(users, count) {
  const selected = [];
  for (let i = 0; i < Math.min(count, users.length); i++) {
    selected.push({ username: users[i].username, refreshToken: users[i].refreshToken });
  }
  selected.forEach((state, index) => {
    renew(state);
    if (index < selected.length - 1) {
      sleep(2.2);
    }
  });
  return selected;
}
