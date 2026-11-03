// STOMP CONNECT over wss:// through Caddy + nginx (run in node:24-alpine with NODE_EXTRA_CA_CERTS).
// Usage: node ws-check.mjs <wss-url> <access-token>   Exit 0 if the broker answers CONNECTED.
const [url, token] = process.argv.slice(2);
const ws = new WebSocket(url);
const timer = setTimeout(() => { console.error('timeout'); process.exit(2); }, 10000);
ws.onopen = () => ws.send(`CONNECT\naccept-version:1.2\nheart-beat:0,0\nAuthorization:Bearer ${token}\n\n\0`);
ws.onmessage = (e) => {
  const frame = String(e.data);
  console.log(frame.split('\n')[0]);
  clearTimeout(timer);
  process.exit(frame.startsWith('CONNECTED') ? 0 : 3);
};
ws.onerror = (e) => { console.error('ws error', e.message ?? e); process.exit(4); };
