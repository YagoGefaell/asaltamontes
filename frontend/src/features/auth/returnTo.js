import { isSafeAppPath } from "../push/webPush.js";

// Where she was going when she had to enter: the event she came from (T60b) or the private address she opened without
// a session (BUG-140). Only a path of the app, never a free address (no open redirect), and never an access page
const ACCESS_PATH = /^\/(access|login|register|forgot-password)(\/|\?|#|$)/i;

/** Where to go after entering: the address she came from, if any, or Home. */
export function returnTo(state) {
  const from = state?.from;
  if (!isSafeAppPath(from)) return "/home";
  const url = new URL(from, window.location.origin);
  const path = url.pathname + url.search + url.hash;
  return ACCESS_PATH.test(path) ? "/home" : path;
}

/** The router state that carries that address on to the other access page (access → login ↔ register). */
export function keepReturnTo(state) {
  return returnTo(state) === "/home" ? undefined : { from: state.from };
}
