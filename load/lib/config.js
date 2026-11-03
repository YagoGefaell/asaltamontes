// Common configuration of the k6 scenarios (T28). Everything can be overridden with `-e NAME=value`.
// See docs/ai/load-testing.md for the whole procedure.

export const BASE_URL = (__ENV.BASE_URL || 'https://app.asaltamontesfemale.com').replace(/\/$/, '');
export const WS_URL = BASE_URL.replace(/^http/, 'ws') + '/ws-asaltamontes';

// Same password for every seed account (the one given to scripts/seed/seed.sh as LT_PASSWORD)
export const PASSWORD = __ENV.LT_PASSWORD || '';

// Virtual users (the first VUS accounts of the pool are used; there must be that many tokens in data/tokens.json)
export const VUS = Number(__ENV.VUS || 100);
// Accounts of the pool (LT_POOL of the seed): the accounts after them are only used by the login sample
export const POOL = Number(__ENV.POOL || 200);
// Chat rooms of the seed (LT_CHAT_ROOMS): pool account N chats in room 1 + (N - 1) % CHAT_ROOMS
export const CHAT_ROOMS = Number(__ENV.CHAT_ROOMS || 10);

// Fixed public_id of the popular event created by the seed (LT_POPULAR_EVENT_ID)
export const POPULAR_EVENT_ID = __ENV.POPULAR_EVENT_ID || '018f0000-0000-7000-8000-00000000f001';

// Think time between pages, as a multiplier (1 = a person reading; 0.2 = hammering)
export const THINK = Number(__ENV.THINK || 1);

// Shape of the load: 0 -> VUS during RAMP, VUS during HOLD. POST /auth/refresh is limited to 30 per minute and IP
// (the laptop's), so the ramp must let in fewer than 25 VUs per minute: by default VUS / 20 minutes, at least 1.
export const RAMP_MIN = Number(__ENV.RAMP_MIN || Math.max(1, Math.ceil(VUS / 20)));
export const HOLD_MIN = Number(__ENV.HOLD_MIN || 5);

// The targets of the task (D-017): p95 < 500 ms in REST, message delivery p95 < 1 s, no 5xx at all.
export const THRESHOLDS = {
  'http_req_duration{kind:api}': ['p(95)<500'],
  // bcrypt (login) is slow on purpose: its own, more generous, limit
  'http_req_duration{kind:login}': ['p(95)<1000'],
  'http_req_failed{kind:api}': ['rate<0.01'],
  server_errors: ['count==0'],
  checks: ['rate>0.99'],
};

export function requirePassword() {
  if (!PASSWORD) {
    throw new Error('Set the password of the seed accounts: -e LT_PASSWORD=...');
  }
}
