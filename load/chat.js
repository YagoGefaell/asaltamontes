// SCENARIO 2 — Chat: N concurrent STOMP connections, each one sending a message to its community chat every few
// seconds. Measures what the user feels: time from SEND until the message (already saved) comes back through
// /user/queue/messages. Every VU also receives the messages of the other members connected to the same room, so each
// sent message is measured as many times as there are VUs in the room. Same clock for sender and receiver (the laptop).
//
//   k6 run -e LT_PASSWORD='...' --summary-export=load/results/chat.json load/chat.js
//   Options: -e VUS=100 -e RAMP_MIN=5 -e HOLD_MIN=5 -e SEND_EVERY_S=8 -e SESSION_S=120 -e CHAT_ROOMS=10 -e BASE_URL=...
//
// The community chat limits each user to 20 messages per minute: SEND_EVERY_S below 3 makes the chat answer with
// errors (counted in stomp_errors). The default (8 s) is a fairly active chat.
import { check } from 'k6';
import ws from 'k6/ws';

import { BASE_URL, CHAT_ROOMS, HOLD_MIN, RAMP_MIN, THRESHOLDS, VUS, WS_URL } from './lib/config.js';
import { get, session } from './lib/api.js';
import { chatDelivery, chatReceived, chatSent, serverErrors, stompErrors } from './lib/metrics.js';
import { frame, parse } from './lib/stomp.js';
import { loadUsers } from './lib/users.js';

const users = loadUsers(open('./data/tokens.json'));
const SEND_EVERY_S = Number(__ENV.SEND_EVERY_S || 8);
const SESSION_S = Number(__ENV.SESSION_S || 120);

export const options = {
  scenarios: {
    chat: {
      executor: 'ramping-vus',
      startVUs: 0,
      stages: [
        { duration: `${RAMP_MIN}m`, target: VUS },
        { duration: `${HOLD_MIN}m`, target: VUS },
        { duration: '30s', target: 0 },
      ],
      gracefulRampDown: '10s',
    },
  },
  thresholds: Object.assign({}, THRESHOLDS, {
    chat_delivery_ms: ['p(95)<1000'],
    stomp_errors: ['count==0'],
  }),
  summaryTrendStats: ['avg', 'med', 'p(90)', 'p(95)', 'p(99)', 'max'],
};

// Room (id of the chat) of this VU: the one of its community "lt-comunidad-NNN", looked up once
let roomId = null;

function findRoom(me) {
  // The seed puts pool account lt_uNNNNN in room 1 + (NNNNN - 1) % CHAT_ROOMS
  const room = 1 + ((Number(me.username.slice(4)) - 1) % CHAT_ROOMS);
  const slug = `lt-comunidad-${String(room).padStart(3, '0')}`;
  const mine = get(me.access, '/api/communities/me?size=50', '/api/communities/me');
  if (mine.status !== 200) {
    return null;
  }
  const communities = mine.json('content');
  const chosen = communities.find((c) => c.slug === slug && c.chat && c.chat.conversationId)
    || communities.find((c) => c.chat && c.chat.conversationId);
  return chosen ? chosen.chat.conversationId : null;
}

export default function () {
  const me = session(users);
  if (!roomId) {
    roomId = findRoom(me);
  }
  if (!check(roomId, { 'the user has a community chat': (id) => id !== null })) {
    return;
  }

  let connected = false;
  const response = ws.connect(WS_URL, { headers: { Origin: BASE_URL }, tags: { name: 'WS /ws-asaltamontes' } }, (socket) => {
    socket.on('open', () => {
      socket.send(frame('CONNECT', { 'accept-version': '1.2', 'heart-beat': '0,0', Authorization: `Bearer ${me.access}` }));
    });

    socket.on('message', (data) => {
      const f = parse(data);
      if (f === null) {
        return;
      }
      if (f.command === 'CONNECTED') {
        connected = true;
        socket.send(frame('SUBSCRIBE', { id: 'sub-0', destination: '/user/queue/messages' }));
        socket.send(frame('SUBSCRIBE', { id: 'sub-1', destination: '/user/queue/errors' }));
        // Out of phase between VUs, so they do not all send in the same second
        socket.setTimeout(() => {
          send(socket);
          socket.setInterval(() => send(socket), SEND_EVERY_S * 1000);
        }, Math.random() * SEND_EVERY_S * 1000);
      } else if (f.command === 'MESSAGE' && f.headers.destination === '/user/queue/messages') {
        const message = JSON.parse(f.body);
        if (typeof message.content === 'string' && message.content.startsWith('lt|')) {
          chatDelivery.add(Date.now() - Number(message.content.split('|')[2]));
          chatReceived.add(1);
        }
      } else if (f.command === 'MESSAGE') {
        // /user/queue/errors: the chat refused something (rate limit, no longer a member...)
        stompErrors.add(1);
        console.warn(`chat error for ${me.username}: ${f.body}`);
      } else if (f.command === 'ERROR') {
        stompErrors.add(1);
        console.warn(`STOMP ERROR for ${me.username}: ${f.headers.message || f.body}`);
        socket.close();
      }
    });

    socket.on('error', (e) => {
      serverErrors.add(1);
      console.warn(`WebSocket error for ${me.username}: ${e.error()}`);
    });

    socket.setTimeout(() => socket.close(), SESSION_S * 1000);
  });

  check(response, { 'WebSocket upgraded (101)': (r) => r && r.status === 101 });
  check(connected, { 'STOMP connected': (c) => c === true });
}

function send(socket) {
  // "lt|<vu>|<epoch ms>|<filler>": the receivers calculate the delay with the timestamp
  const content = `lt|${__VU}|${Date.now()}|carrera por la montaña`;
  socket.send(frame('SEND', { destination: '/app/chat.send', 'content-type': 'application/json' },
    JSON.stringify({ conversationId: roomId, content })));
  chatSent.add(1);
}
