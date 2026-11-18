/**
 * What this client is showing, for the server to decide whether a push is redundant (T49a, D-046): whether the app
 * is visible and which chat is open. The chat is set by the conversations provider; useWebSocket sends it.
 */
let openChatId = null;
const listeners = new Set();

export function setPresenceChat(conversationId) {
  const next = conversationId || null;
  if (next === openChatId) return;
  openChatId = next;
  listeners.forEach((listener) => listener());
}

/** Calls the listener when the open chat changes; returns the function that stops it. */
export function subscribePresenceChat(listener) {
  listeners.add(listener);
  return () => listeners.delete(listener);
}

/** Body of the STOMP message to /app/presence. The chat only counts while the app is visible. */
export function presencePayload(visible) {
  return visible && openChatId ? { visible: true, conversationId: String(openChatId) } : { visible: Boolean(visible) };
}
