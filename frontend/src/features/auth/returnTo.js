// T60b: after logging in or signing up from the public page of an event she goes back to it. Only an event of the
// app: never a free address (no open redirect)
const RETURN_TO = /^\/events\/[0-9a-fA-F-]{36}$/;

/** Where to go after entering: the event she came from, if any, or Home. */
export function returnTo(state) {
  const from = state?.from;
  return typeof from === "string" && RETURN_TO.test(from) ? from : "/home";
}

/** The router state that carries that event on to the other access page (login ↔ register). */
export function keepReturnTo(state) {
  return returnTo(state) === "/home" ? undefined : { from: state.from };
}
