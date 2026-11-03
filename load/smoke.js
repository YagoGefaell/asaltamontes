// SMOKE TEST (30 seconds, 1 VU): check that the seed, the password and the URL are right BEFORE the long scenarios.
// Needs NO tokens file: it makes ONE real login (lt_u00001), calls the main endpoints once, sends one chat message and
// joins/leaves the popular event.
//
//   k6 run -e LT_PASSWORD='...' load/smoke.js        (-e BASE_URL=... for another server)
import { check, fail } from 'k6';
import ws from 'k6/ws';

import { BASE_URL, POPULAR_EVENT_ID, WS_URL, requirePassword, PASSWORD } from './lib/config.js';
import { get, login, post, refresh, userName } from './lib/api.js';
import { frame, parse } from './lib/stomp.js';

export const options = {
  vus: 1,
  iterations: 1,
  thresholds: { checks: ['rate==1'], server_errors: ['count==0'] },
};

export default function () {
  requirePassword();
  const session = login(userName(1), PASSWORD);
  if (!session) {
    fail(`Login of ${userName(1)} failed: wrong LT_PASSWORD, seed not loaded, rate limit or wrong BASE_URL (${BASE_URL})`);
  }
  const renewed = refresh(session.refreshToken);
  check(renewed, { 'refresh gives an access token': (r) => r !== null });
  const token = renewed.access;

  const reads = [
    ['/api/users/me', '/api/users/me'],
    ['/api/feed?limit=20', '/api/feed'],
    ['/api/recommendations/users?limit=6', '/api/recommendations/users'],
    ['/api/recommendations/communities?limit=6', '/api/recommendations/communities'],
    ['/api/notifications/unread-count', '/api/notifications/unread-count'],
    ['/api/conversations', '/api/conversations'],
    ['/api/events?size=20', '/api/events'],
    [`/api/events/${POPULAR_EVENT_ID}`, '/api/events/{id}'],
    ['/api/communities?size=20', '/api/communities'],
  ];
  reads.forEach(([path, name]) => {
    const res = get(token, path, name);
    check(res, { [`GET ${name} 200`]: (r) => r.status === 200 });
  });

  const joined = post(token, `/api/events/${POPULAR_EVENT_ID}/join`, '/api/events/{id}/join');
  check(joined, { 'join popular event 200': (r) => r.status === 200 });
  const left = post(token, `/api/events/${POPULAR_EVENT_ID}/leave`, '/api/events/{id}/leave');
  check(left, { 'leave popular event 200': (r) => r.status === 200 });

  // Chat: one message to the room of lt_u00001 and wait for it to come back through the WebSocket
  const mine = get(token, '/api/communities/me?size=50', '/api/communities/me');
  const room = mine.status === 200
    ? mine.json('content').find((c) => c.slug === 'lt-comunidad-001' && c.chat && c.chat.conversationId)
    : null;
  if (!check(room, { 'lt_u00001 has the chat of lt-comunidad-001': (c) => !!c })) {
    return;
  }
  let echoed = false;
  const response = ws.connect(WS_URL, { headers: { Origin: BASE_URL } }, (socket) => {
    socket.on('open', () => socket.send(frame('CONNECT', { 'accept-version': '1.2', 'heart-beat': '0,0', Authorization: `Bearer ${token}` })));
    socket.on('message', (data) => {
      const f = parse(data);
      if (f === null) {
        return;
      }
      if (f.command === 'CONNECTED') {
        socket.send(frame('SUBSCRIBE', { id: 'sub-0', destination: '/user/queue/messages' }));
        socket.send(frame('SEND', { destination: '/app/chat.send', 'content-type': 'application/json' },
          JSON.stringify({ conversationId: room.chat.conversationId, content: `lt|0|${Date.now()}|smoke` })));
      } else if (f.command === 'MESSAGE') {
        echoed = true;
        socket.close();
      } else if (f.command === 'ERROR') {
        socket.close();
      }
    });
    socket.setTimeout(() => socket.close(), 10000);
  });
  check(response, { 'WebSocket upgraded (101)': (r) => r && r.status === 101 });
  check(echoed, { 'the chat message came back': (e) => e === true });
}
