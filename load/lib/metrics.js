import { Counter, Trend } from 'k6/metrics';

// Any response >= 500 or a network failure, in any request. The target is 0.
export const serverErrors = new Counter('server_errors');
// 429 from the rate limits of the backend (informative: they are protections, not failures of the server)
export const rateLimited = new Counter('rate_limited');

// Chat
export const chatDelivery = new Trend('chat_delivery_ms', true);
export const chatSent = new Counter('chat_sent');
export const chatReceived = new Counter('chat_received');
export const stompErrors = new Counter('stomp_errors');

// Sign-up burst
export const joinGoing = new Counter('join_going');
export const joinWaitlist = new Counter('join_waitlist');
